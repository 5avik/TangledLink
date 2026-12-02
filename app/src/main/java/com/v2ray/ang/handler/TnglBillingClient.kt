package com.v2ray.ang.handler

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class BillingPlan(val id: String, val amountKopecks: Int, val days: Int)
data class BillingOrder(val id: String, val account: String, val status: String, val expiresAt: Long?, val pendingSync: Boolean, val paymentUrl: String? = null, val amountKopecks: Int? = null, val promoCode: String? = null)
data class BillingSnapshot(val plan: BillingPlan, val instructions: String, val order: BillingOrder?, val plans: List<BillingPlan> = listOf(plan), val keyedPurchases: Boolean = false)

interface BillingGateway {
    fun load(): BillingSnapshot
    fun loadOrder(orderId: String): BillingSnapshot = load()
    fun createNew(planId: String, email: String, promoCode: String, purchaseKey: String): BillingOrder =
        throw TnglAuthException("billing_unavailable")
    fun resume(orderId: String): BillingOrder = throw TnglAuthException("billing_unavailable")
    fun create(planId: String): BillingOrder
    fun create(planId: String, email: String): BillingOrder = create(planId)
    fun create(planId: String, email: String, promoCode: String): BillingOrder =
        if (promoCode.isEmpty()) create(planId, email) else throw TnglAuthException("billing_unavailable")
}

object TnglBillingClient : BillingGateway {
    // Payment links come only from an authenticated server order.

    private val client = OkHttpClient.Builder().connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS).callTimeout(35, TimeUnit.SECONDS)
        .followRedirects(false).followSslRedirects(false).build()

    private fun sessionToken() = TnglSessionStore.token() ?: throw TnglAuthException("session_expired")

    private fun request(path: String, payload: JSONObject? = null, token: String = sessionToken()): JSONObject {
        val builder = Request.Builder().url(TnglAuthClient.BASE_URL + path)
            .header("Authorization", "Bearer $token")

        if (payload != null) builder.post(payload.toString().toRequestBody("application/json".toMediaType()))
        return client.newCall(builder.build()).execute().use { response ->
            val data = runCatching { JSONObject(response.body.string()) }.getOrNull()
            if ((response.code == 404 && data?.optString("error") != "order_not_found") || response.code == 501)
                throw TnglAuthException("billing_unavailable")
            if (!response.isSuccessful) throw TnglAuthException(data?.optString("error") ?: "server_error")
            data ?: throw TnglAuthException("server_error")
        }
    }
    internal fun order(data: JSONObject): BillingOrder = BillingOrder(
        data.getString("id"), data.getString("account"), data.getString("status"),
        if (data.isNull("expiresAt")) null else data.getLong("expiresAt"),
        data.optBoolean("pendingSync"), data.optString("paymentUrl").takeIf { it.startsWith("https://") },
        if (data.isNull("amountKopecks")) null else data.getInt("amountKopecks"),
        data.optString("promoCode").takeIf { it.isNotBlank() && it != "null" }
    )
    private val checkoutStorage get() = com.tencent.mmkv.MMKV.mmkvWithID("tngl_billing")

    private fun orderKey(token: String): String = java.security.MessageDigest.getInstance("SHA-256")
        .digest(token.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }

    override fun load(): BillingSnapshot {
        val token = sessionToken()
        val key = orderKey(token)
        val id = checkoutStorage.decodeString(key)
        if (id != null) {
            try {
                return loadSnapshot(orderPath(id), token)
            } catch (e: TnglAuthException) {
                if (e.errorCode != "order_not_found") throw e
                if (checkoutStorage.decodeString(key) == id) checkoutStorage.removeValueForKey(key)
            }
        }
        return loadSnapshot("/v1/billing", token)
    }

    private fun orderPath(id: String) = "/v1/billing/orders/${android.net.Uri.encode(id)}"

    override fun loadOrder(orderId: String): BillingSnapshot = loadSnapshot(orderPath(orderId), sessionToken())

    private fun loadSnapshot(path: String, token: String): BillingSnapshot {
        val data = request(path, token = token)
        val plan = data.getJSONObject("plan")
        check(plan.getString("currency") == "RUB")
        return BillingSnapshot(
            BillingPlan(plan.getString("id"), plan.getInt("amountKopecks"), plan.getInt("days")),
            data.getString("instructions"), data.optJSONObject("order")?.let(::order),
            data.optJSONArray("plans")?.let { list -> (0 until list.length()).map { i ->
                val p = list.getJSONObject(i)
                BillingPlan(p.getString("id"), p.getInt("amountKopecks"), p.getInt("days"))
            } } ?: listOf(BillingPlan(plan.getString("id"), plan.getInt("amountKopecks"), plan.getInt("days"))),
            keyedPurchases = data.optBoolean("keyedPurchases")
        )
    }
    override fun resume(orderId: String): BillingOrder =
        order(request("/v1/billing/orders", JSONObject().put("orderId", orderId)).getJSONObject("order"))
    override fun create(planId: String): BillingOrder = create(planId, "")
    override fun create(planId: String, email: String): BillingOrder =
        create(planId, email, "")
    override fun create(planId: String, email: String, promoCode: String): BillingOrder =
        order(request("/v1/billing/orders", JSONObject().put("planId", planId).put("email", email)
            .put("promoCode", promoCode)).getJSONObject("order"))

    override fun createNew(planId: String, email: String, promoCode: String, purchaseKey: String): BillingOrder {
        val token = sessionToken()
        val result = order(request("/v1/billing/orders", JSONObject().put("planId", planId).put("email", email)
            .put("promoCode", promoCode).put("purchaseKey", purchaseKey), token).getJSONObject("order"))
        checkoutStorage.encode(orderKey(token), result.id)
        return result
    }
}
