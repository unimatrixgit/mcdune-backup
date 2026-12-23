import {money} from './postbank-catalogue.mjs';
// Read-only projection of the existing credit worker's queues. No processing here.
export async function pendingCredit(db,{page,now}){
 const offset=(page-1)*25;
 const rows=await db.query(`SELECT q.*,e.display_name entity_name,a.account_number FROM (
 SELECT l.id queue_id,l.id loan_id,l.entity_id,l.account_id,l.product_key,l.principal_minor amount_minor,COALESCE(l.queued_at,l.updated_at) queued_at,l.state status,'payout' kind
 FROM pb_credit_loans l WHERE l.state IN ('approved_pending','payout_queued')
 UNION ALL
 SELECT x.id,x.loan_id,l.entity_id,l.account_id,l.product_key,x.amount_minor,x.created_at,x.state,x.kind
 FROM pb_credit_actions x JOIN pb_credit_loans l ON l.id=x.loan_id WHERE x.state='queued'
 UNION ALL
 SELECT CONCAT(i.loan_id,':',i.sequence_no),i.loan_id,l.entity_id,l.account_id,l.product_key,i.principal_minor+i.interest_minor-i.paid_principal-i.paid_interest,i.due_at,i.state,'instalment'
 FROM pb_credit_instalments i JOIN pb_credit_loans l ON l.id=i.loan_id
 WHERE l.state IN ('active','arrears') AND l.next_due_at<=? AND i.due_at<=? AND i.state IN ('pending','late') AND i.principal_minor+i.interest_minor>i.paid_principal+i.paid_interest
 ) q JOIN pb_entities e ON e.id=q.entity_id JOIN pb_accounts a ON a.id=q.account_id
 ORDER BY q.queued_at,q.queue_id LIMIT 26 OFFSET ${offset}`,[now,now]);
 return {records:rows.slice(0,25).map(r=>({id:r.queue_id,loanId:r.loan_id,kind:r.kind,state:r.status,productKey:r.product_key,entity:r.entity_name,accountNumber:r.account_number,amount:money(r.amount_minor),createdAt:Number(r.queued_at)})),hasMore:rows.length>25};
}
