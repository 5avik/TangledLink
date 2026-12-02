import {test} from 'node:test';
import assert from 'node:assert/strict';
import {mkdtempSync,rmSync} from 'node:fs';
import {tmpdir} from 'node:os';
import {join} from 'node:path';
import {createBilling} from './billing.mjs';
import {createLava,LAVA_PLANS} from './lava.mjs';
import {DatabaseSync} from 'node:sqlite';

const invoiceId='11111111-1111-4111-8111-111111111111', secret='s'.repeat(64);
function fixture(plan=LAVA_PLANS[0]) {
  const dir=mkdtempSync(join(tmpdir(),'lava-test-')),path=join(dir,'billing.sqlite');
  let expiry=2000000000000, writes=0, creations=0, status='COMPLETED',amount=plan.amountKopecks/100, email='buyer@example.com',fail=false,failCreation=false;
  const panel={
    getClient:async()=>({client:{id:1,enable:true,expiryTime:expiry,totalGB:0},usedTraffic:0,inboundIds:[1]}),
    setExpiry:async(account,before,target)=>{expiry=target;writes++;if(fail){fail=false;throw new Error('ambiguous');}return {};}
  };
  const billing=createBilling({path,panel,instructions:'Test',clock:()=>1900000000000});
  let creationAmount=plan.amountKopecks/100, rejectPromo=false;
  const requests=[];
  const fetcher=async(url,options)=>{
    if(options.method==='POST'){
      creations++;
      if (failCreation) throw new Error('ambiguous invoice timeout');
      const request=JSON.parse(options.body);requests.push(request);
      if(rejectPromo) return {ok:false,status:400,json:async()=>({error:'invalid promo'})};
      assert.equal(request.periodicity,'ONE_TIME');
      assert.equal(request.paymentProvider,'PAY2ME');
      assert.equal(request.paymentMethod,'SBP');
      for (const field of ['successful_return_url','failure_return_url','cancel_return_url'])
        assert.equal(request[field],'https://app.tngl.pro/billing/return');
      return {ok:true,json:async()=>({id:creations===1?invoiceId:'22222222-2222-4222-8222-222222222222',amountTotal:{currency:'RUB',amount:creationAmount},paymentUrl:creationAmount === 0 ? null : 'https://pay.lava.top/test'})};
    }
    return {ok:true,json:async()=>({id:url.split('/').at(-1),type:'ONE_TIME',status,receipt:{amount,currency:'RUB'},buyer:{email}})};
  };
  let lava=createLava({path,billing,key:'test-key',secret,fetcher});
  return {billing,get lava(){return lava},get writes(){return writes},get creations(){return creations},get expiry(){return expiry},
    requests,setCreationAmount:v=>creationAmount=v,rejectPromo:v=>rejectPromo=v,
    setAmount:v=>amount=v,setStatus:v=>status=v,setEmail:v=>email=v,ambiguous:()=>fail=true,failCreation:()=>failCreation=true,
    restart(){lava.close();lava=createLava({path,billing,key:'test-key',secret,fetcher});},
    cleanup(){lava.close();billing.close();rmSync(dir,{recursive:true,force:true});},path};
}
test('authenticated webhook and API verification apply one absolute renewal across duplicate delivery/restart',async()=>{
 const f=fixture();try{
  assert.throws(()=>f.lava.authenticate('wrong'),{code:'invalid_webhook_key'});
  f.lava.authenticate(secret);
  await assert.rejects(f.lava.checkout('svk','month30','svk'),{code:'invalid_email'});
  await assert.rejects(f.lava.checkout('svk','unknown','buyer@example.com'),{code:'invalid_plan'});
  const order=await f.lava.checkout('svk','month30','buyer@example.com');
  assert.equal(order.account,'svk');assert.match(order.paymentUrl,/^https:/);assert.equal(f.writes,0);
  await f.lava.checkout('svk','month30','other@example.com');assert.equal(f.creations,1);
  await assert.rejects(f.billing.confirm(order.id),{code:'provider_confirmation_required'});
  await assert.rejects(f.billing.reset(order.id),{code:'provider_order_cannot_reset'});
  f.lava.receive({eventType:'payment.success',contractId:invoiceId});
  f.restart();await f.lava.processPending();
  assert.equal(f.billing.latest('svk').status,'paid');assert.equal(f.expiry,2000000000000+30*86400000);
  f.lava.receive({eventType:'payment.success',contractId:invoiceId});await f.lava.processPending();assert.equal(f.writes,1);
 }finally{f.cleanup();}
});
test('failed, forged, unknown, wrong amount or wrong buyer never grant access',async()=>{
 const f=fixture();try{
  await f.lava.checkout('svk','month30','buyer@example.com');
  f.setStatus('NEW');
  f.lava.receive({eventType:'payment.failed',contractId:invoiceId});
  f.lava.receive({eventType:'payment.success',contractId:'22222222-2222-4222-8222-222222222222'});
  await f.lava.processPending();assert.equal(f.writes,0);
  f.lava.receive({eventType:'payment.success',contractId:invoiceId,amount:150,status:'completed'});
  f.setStatus('COMPLETED');f.setAmount(1);await f.lava.processPending();assert.equal(f.writes,0);
  f.setAmount(150);f.setEmail('wrong@example.com');await f.lava.processPending();assert.equal(f.writes,0);
  f.setEmail('buyer@example.com');f.setStatus('NEW');await f.lava.processPending();assert.equal(f.writes,0);
  f.setStatus('COMPLETED');f.ambiguous();await f.lava.processPending();
  const target=f.expiry;assert.equal(f.billing.latest('svk').status,'retry');
  f.restart();await f.lava.processPending();assert.equal(f.expiry,target);assert.equal(f.billing.latest('svk').status,'paid');
 }finally{f.cleanup();}
});
test('ambiguous invoice creation is never repeated',async()=>{
 const f=fixture();try{
  f.lava.close();
  const bad=createLava({path:f.path,key:'key',secret,billing:f.billing,fetcher:async()=>{throw new Error('timeout')}});
  try{
   await assert.rejects(bad.checkout('svk','month30','buyer@example.com'),{code:'lava_unavailable'});
   await assert.rejects(bad.checkout('svk','month30','buyer@example.com'),{code:'invoice_requires_review'});
  }finally{bad.close();}
  f.restart();
 }finally{f.cleanup();}
});
test('every offer renews by its own stored duration and amount',async()=>{
 for(const plan of LAVA_PLANS){
  const f=fixture(plan);try{
   const o=await f.lava.checkout('svk',plan.id,'buyer@example.com');
   assert.equal(o.days,plan.days);assert.equal(o.amountKopecks,plan.amountKopecks);
   await f.lava.processPending();
   assert.equal(f.expiry,2000000000000+plan.days*86400000);
  }finally{f.cleanup();}
 }
});
test('legacy card invoice migrates once and both invoice IDs retain the same renewal',async()=>{
 const f=fixture();try{
  const o=await f.lava.checkout('svk','month30','buyer@example.com');
  const db=new DatabaseSync(f.path);
  db.prepare("UPDATE lava_invoices SET payment_method='legacy' WHERE order_id=?").run(o.id);db.close();
  f.setStatus('IN_PROGRESS');
  assert.deepEqual(await f.lava.upgradeLegacy(),{upgraded:1,waiting:0});
  assert.deepEqual(await f.lava.upgradeLegacy(),{upgraded:0,waiting:0});
  assert.equal(f.creations,2);
  f.setStatus('COMPLETED');
  // The old card invoice can still pay late. Its saved mapping must work.
  await f.lava.processPending();
  assert.equal(f.billing.latest('svk').status,'paid');
  assert.equal(f.writes,1);
  await f.billing.confirm(o.id,'lava:22222222-2222-4222-8222-222222222222');
  assert.equal(f.writes,1);
 }finally{f.cleanup();}
});
test('explicit retry replaces only a verified failed invoice and retains late settlement',async()=>{
 const f=fixture();try{
  const order=await f.lava.checkout('svk','month30','buyer@example.com');
  f.setStatus('NEW');
  assert.equal((await f.lava.resume('svk',order.id)).id,order.id);
  assert.equal(f.creations,1);
  f.setStatus('IN_PROGRESS');
  await f.lava.resume('svk',order.id);assert.equal(f.creations,1);
  f.setStatus('FAILED');
  const replacement=await f.lava.resume('svk',order.id);
  assert.equal(replacement.id,order.id);assert.equal(replacement.status,'pending');
  assert.equal(f.creations,2);assert.equal(f.writes,0);
  const db=new DatabaseSync(f.path);
  assert.equal(db.prepare('SELECT invoice_id FROM lava_previous_invoices').get().invoice_id,invoiceId);
  assert.notEqual(db.prepare('SELECT invoice_id FROM lava_invoices').get().invoice_id,invoiceId);db.close();
  f.setStatus('NEW');await f.lava.resume('svk',order.id);assert.equal(f.creations,2);
  f.restart();f.setStatus('COMPLETED');await f.lava.processPending();
  assert.equal(f.billing.latest('svk').status,'paid');assert.equal(f.writes,1);
  assert.equal((await f.lava.resume('svk',order.id)).paymentUrl,null);
  assert.equal(f.creations,2);
 }finally{f.cleanup();}
});
test('retry isolates account and order and never issues another invoice after payment',async()=>{
 const f=fixture();try{
  const order=await f.lava.checkout('svk','month30','buyer@example.com');
  for(const [account,id] of [['other',order.id],['svk','unknown'],['svk',null]])
   await assert.rejects(f.lava.resume(account,id),{code:'order_not_found'});
  assert.equal(f.creations,1);
  const paid=await f.lava.resume('svk',order.id);
  assert.equal(paid.status,'paid');assert.equal(paid.paymentUrl,null);
  assert.equal(f.creations,1);assert.equal(f.writes,1);
 }finally{f.cleanup();}
});
test('mismatched payment details or unknown status cannot authorize replacement',async()=>{
 const f=fixture();try{
  const order=await f.lava.checkout('svk','month30','buyer@example.com');
  f.setStatus('FAILED');f.setAmount(1);
  await assert.rejects(f.lava.resume('svk',order.id),{code:'lava_payment_mismatch'});
  f.setAmount(150);f.setEmail('other@example.com');
  await assert.rejects(f.lava.resume('svk',order.id),{code:'lava_payment_mismatch'});
  f.setEmail('buyer@example.com');f.setStatus('UNKNOWN');
  await assert.rejects(f.lava.resume('svk',order.id),{code:'invoice_requires_review'});
  assert.equal(f.creations,1);assert.equal(f.writes,0);
 }finally{f.cleanup();}
});
test('concurrent retries claim a failed invoice once',async()=>{
 const f=fixture();try{
  const order=await f.lava.checkout('svk','month30','buyer@example.com');f.setStatus('FAILED');
  const results=await Promise.allSettled([f.lava.resume('svk',order.id),f.lava.resume('svk',order.id)]);
  assert.equal(results.filter(r=>r.status==='fulfilled').length,1);
  assert.equal(f.creations,2);assert.equal(f.writes,0);
 }finally{f.cleanup();}
});
test('ambiguous replacement is not retried after restart and keeps the old mapping',async()=>{
 const f=fixture();try{
  const order=await f.lava.checkout('svk','month30','buyer@example.com');f.setStatus('FAILED');f.failCreation();
  await assert.rejects(f.lava.resume('svk',order.id),{code:'lava_unavailable'});
  f.restart();
  await assert.rejects(f.lava.resume('svk',order.id),{code:'invoice_requires_review'});
  assert.equal(f.creations,2);
  // Even a late payment of the original invoice still renews this exact order.
  f.setStatus('COMPLETED');await f.lava.processPending();
  assert.equal(f.billing.latest('svk').status,'paid');assert.equal(f.writes,1);
 }finally{f.cleanup();}
});
test('Lava promo quote is persisted and a discounted receipt renews the full duration once',async()=>{
 const f=fixture();try{
  f.setCreationAmount(100.01);f.setAmount(100.01);
  const order=await f.lava.checkout('svk','month30','buyer@example.com',{promoCode:' sotka '});
  assert.equal(f.requests[0].promoCode,'SOTKA');assert.equal(order.amountKopecks,10001);
  assert.equal(order.promoCode,'SOTKA');assert.equal(order.days,30);
  await f.lava.checkout('svk','month30','buyer@example.com',{promoCode:'SOTKA'});
  assert.equal(f.creations,1);
  await assert.rejects(f.lava.checkout('svk','month30','buyer@example.com'),{code:'promo_order_locked'});
  f.restart();f.setStatus('FAILED');await f.lava.resume('svk',order.id);
  assert.equal(f.requests[1].promoCode,'SOTKA');
  f.setStatus('COMPLETED');await f.lava.processPending();await f.lava.processPending();
  assert.equal(f.billing.latest('svk').amountKopecks,10001);assert.equal(f.writes,1);
  assert.equal(f.expiry,2000000000000+30*86400000);
 }finally{f.cleanup();}
});
test('invalid promo format and definite rejection allow correction without ambiguous retry',async()=>{
 const f=fixture();try{
  for(const code of ['x','кириллица','BAD CODE',123])
   await assert.rejects(f.lava.checkout('svk','month30','buyer@example.com',{promoCode:code}),{code:'invalid_promo'});
  assert.equal(f.creations,0);
  f.rejectPromo(true);
  await assert.rejects(f.lava.checkout('svk','month30','buyer@example.com',{promoCode:'EXPIRED'}),{code:'invalid_promo'});
  assert.equal(f.writes,0);
  f.rejectPromo(false);await f.lava.checkout('svk','month30','buyer@example.com');
  assert.equal(f.creations,2);
 }finally{f.cleanup();}
});
test('client cannot supply a discount and discounted invoices require the exact saved receipt',async()=>{
 for(const quoted of [-1,151,100.005]){
  const f=fixture();try{
   f.setCreationAmount(quoted);
   await assert.rejects(f.lava.checkout('svk','month30','buyer@example.com',{promoCode:'SOTKA'}),{code:'lava_invoice_mismatch'});
   assert.equal(f.writes,0);
  }finally{f.cleanup();}
 }
 const f=fixture();try{
  f.setCreationAmount(100);
  await assert.rejects(f.lava.checkout('svk','month30','buyer@example.com'),{code:'lava_invoice_mismatch'});
  assert.equal(f.writes,0);
 }finally{f.cleanup();}
 const g=fixture();try{
  g.setCreationAmount(100);g.setAmount(99);
  await g.lava.checkout('svk','month30','buyer@example.com',{promoCode:'SOTKA'});
  await g.lava.processPending();assert.equal(g.writes,0);
  g.setAmount(100);await g.lava.processPending();assert.equal(g.writes,1);
 }finally{g.cleanup();}
});
test('periods and prices are fixed server-side',()=>{
 assert.deepEqual(LAVA_PLANS.map(p=>[p.days,p.amountKopecks]),[[30,15000],[90,45000],[180,90000],[360,180000]]);
});

test('authenticated purchase keys isolate orders, recover retries and preserve independent renewals', async () => {
  const f = fixture();
  try {
    const buy = (purchaseKey, promoCode = '') =>
      f.lava.checkout('svk', 'month30', 'buyer@example.com', { purchaseKey, promoCode });
    const firstKey = 'a'.repeat(43), secondKey = 'b'.repeat(43);
    const [first, repeated] = await Promise.all([buy(firstKey), buy(firstKey)]);
    const second = await buy(secondKey);
    assert.equal(first.id, repeated.id);
    assert.notEqual(first.id, second.id);
    assert.equal(f.creations, 2);
    assert.equal(f.billing.latest('svk'), null);
    await assert.rejects(buy(firstKey, 'OTHER'), { code: 'checkout_changed' });
    await assert.rejects(f.lava.resume('other', first.id), { code: 'order_not_found' });

    f.setStatus('NEW');
    assert.equal((await f.lava.cancel(first.id)).status, 'cancelled');
    assert.equal((await buy(firstKey)).status, 'cancelled');
    f.restart();
    f.setStatus('COMPLETED');
    await f.lava.processPending();
    assert.equal(f.billing.get(first.id).status, 'paid');
    assert.equal(f.billing.get(second.id).status, 'paid');
    assert.equal(f.expiry, 2000000000000 + 60 * 86400000);
    await buy(firstKey);
    await f.lava.processPending();
    assert.equal(f.writes, 2);
    assert.equal(f.creations, 2);
  } finally { f.cleanup(); }
});

test('zero-cost keyed order needs provider confirmation and never has a checkout URL', async () => {
  const f = fixture();
  try {
    f.setCreationAmount(0);
    f.setAmount(0);
    f.setStatus('NEW');
    const order = await f.lava.checkout('svk', 'month30', 'buyer@example.com',
      { purchaseKey: 'z'.repeat(43), promoCode: 'FREE100' });
    assert.equal(order.amountKopecks, 0);
    assert.equal(order.paymentUrl, null);
    await f.lava.processPending();
    assert.equal(f.writes, 0);
    f.setStatus('COMPLETED');
    await f.lava.processPending();
    assert.equal(f.billing.get(order.id).status, 'paid');
    assert.equal(f.writes, 1);
  } finally { f.cleanup(); }
});
