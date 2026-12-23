import {element as el} from './cp-v2-page-template.mjs';
const labels={officer:'Officer',branch_lead:'Branch Lead',department_head:'Department Head',executive:'Executive',owner_ceo:'Owner & CEO'};
const money=value=>(Number(value)/100).toFixed(2);
export async function renderPayroll(host,{api,isActive=()=>true}={}){
 const data=await api.request('/api/bank/admin/payroll');if(!isActive())return;
 host.replaceChildren(el('h2','People & Organisation'),el('p','One monthly salary per person, using the highest active rank. Missing personal current accounts receive free Start banking.'));
 const cycle=data.cycle,cyclePanel=el('section',undefined,'pb-payroll-cycle'),cycleStatus=el('p'),run=el('button','Run Wage Cycle');
 cycleStatus.setAttribute('role','status');run.type='button';run.disabled=!cycle?.canRun;
 cyclePanel.append(el('h3','Manual wage cycle'));
 if(cycle){
  cyclePanel.append(el('p',cycle.period+' · '+cycle.state.replaceAll('_',' ')+' · '+cycle.paidCount+' paid · '+cycle.pendingCount+' pending'),el('p','Pending net wages: '+money(cycle.netMinor)+' DM · Tax and social contributions: '+money(cycle.taxMinor)+' DM · Total P&O issue: '+money(cycle.employerCostMinor)+' DM.'),el('p','P&O issuer balance: '+(cycle.issuerBalanceMinor===null?'Unavailable':money(cycle.issuerBalanceMinor)+' DM')+'. P&O issues wages using the existing payroll mechanism; the bank treasury is not charged.','pb-muted'));
  if(!cycle.enabled)cyclePanel.append(el('p','Enable and save payroll settings before running a wage cycle.'));
  else if(cycle.state==='completed')cyclePanel.append(el('p','This month’s wage cycle is complete. It cannot be paid again.'));
  else if(!cycle.pendingCount)cyclePanel.append(el('p','No staff are awaiting payment in this cycle.'));
 }
 const additional=el('button',data.additionalCycle?.cycleId?'Resume Additional Wage Cycle':'Run Additional Wage Cycle'),refresh=el('button','Refresh wage status');additional.type=refresh.type='button';additional.disabled=!data.additionalCycle?.canRun;refresh.onclick=()=>renderPayroll(host,{api,isActive});if(data.additionalCycle)cyclePanel.append(el('p','Additional cycle preview: '+data.additionalCycle.pendingCount+' staff · '+money(data.additionalCycle.netMinor)+' DM net wages · '+money(data.additionalCycle.taxMinor)+' DM contributions.'));cyclePanel.append(run,additional,refresh,el('p','An additional cycle pays the full current wages again. It has its own confirmation and payment reference.','pb-muted'),cycleStatus);host.append(cyclePanel);
 const form=el('form',undefined,'pb-transfer-form pb-payroll-form'),enabled=el('input'),day=el('input'),reason=el('input'),status=el('p'),save=el('button','Save payroll settings');
 enabled.type='checkbox';enabled.checked=data.policy.value.enabled;
 day.type='number';day.min='1';day.max='28';day.step='1';day.required=true;day.value=data.policy.value.payDay;
 reason.required=true;reason.minLength=5;reason.maxLength=200;
 const field=(label,input)=>{const box=el('label',undefined,'pb-transfer-field');box.append(el('span',label),input);return box;};
 form.append(field('Automatic monthly payroll',enabled),field('Payment day of the month',day));
 const wrap=el('div',undefined,'pb-ledger-scroll'),table=el('table',undefined,'pb-ledger'),head=el('thead'),header=el('tr'),body=el('tbody'),inputs=new Map();
 for(const title of ['Rank','Net salary · DM','Gross · DM','Employee social · DM','Income tax · DM','Employer social · DM','Employer cost · DM'])header.append(el('th',title));head.append(header);
 for(const rank of data.ranks){const row=el('tr'),input=el('input');input.type='number';input.min='1';input.max='1000000';input.step='0.01';input.required=true;input.value=money(rank.net);input.setAttribute('aria-label',labels[rank.role]+' net salary in DM');inputs.set(rank.role,input);const edit=el('td');edit.append(input);row.append(el('th',labels[rank.role]),edit);for(const key of ['gross','employeeSocial','incomeTax','employerSocial','employerCost'])row.append(el('td',money(rank[key])));body.append(row);}
 table.append(head,body);wrap.append(table);form.append(wrap,el('p',data.eligibleCount+' eligible staff · Figures use the current payroll tax model. Save to recalculate edited net wages.','pb-muted'),field('Reason for this change',reason),save,status);host.append(form);
 save.type='submit';let busy=false,confirming=false;
 run.onclick=()=>openConfirmation(cycle,run);additional.onclick=()=>openConfirmation(data.additionalCycle,additional);
 function openConfirmation(cycle,trigger){
  if(busy||confirming||trigger.disabled||!isActive())return;confirming=true;run.disabled=additional.disabled=refresh.disabled=save.disabled=true;
  const confirmation=el('form',undefined,'pb-transfer-form'),reason=el('input'),accepted=el('input'),submit=el('button','Confirm wage payment'),cancel=el('button','Cancel');
  reason.required=true;reason.minLength=5;reason.maxLength=200;accepted.type='checkbox';accepted.required=true;submit.type='submit';cancel.type='button';
  const recipients=el('ul');for(const person of cycle.recipients)recipients.append(el('li',person.name+' · '+money(person.netMinor)+' DM'));
  confirmation.append(el('h4',(cycle.mode==='additional'?'Confirm ADDITIONAL wage cycle · ':'Confirm wage cycle · ')+cycle.period),el('p',cycle.mode==='additional'?'This is an EXTRA full wage payment, including staff already paid this month. Confirming creates one additional cycle. Retrying the same cycle never pays a person twice.':'This pays the current month using saved payroll settings, even before the scheduled payment day. Each person can be paid once per monthly cycle. Failed items remain pending for review and retry.'),recipients,field('Reason for running this cycle',reason),field('I confirm payment of '+money(cycle.netMinor)+' DM net wages and '+money(cycle.taxMinor)+' DM contributions for '+cycle.pendingCount+' staff.',accepted),submit,cancel);
  cyclePanel.append(confirmation);reason.focus();
  cancel.onclick=()=>{if(busy)return;confirmation.remove();confirming=false;run.disabled=!data.cycle.canRun;additional.disabled=!data.additionalCycle?.canRun;refresh.disabled=save.disabled=false;trigger.focus();};
  confirmation.onsubmit=async event=>{
   event.preventDefault();if(busy||!isActive()||!confirmation.reportValidity()||!accepted.checked||reason.value.trim().length<5)return;
   busy=true;submit.disabled=true;cancel.disabled=true;save.disabled=true;reason.disabled=true;accepted.disabled=true;cycleStatus.textContent='Running the confirmed wage cycle…';
   const input={...(cycle.mode==='additional'?{mode:'additional'}:{}),requestId:crypto.randomUUID(),period:cycle.period,previewKey:cycle.previewKey,reason:reason.value.trim(),confirmed:true};
   try{
    const result=await api.request('/api/bank/admin/payroll/run',input);if(!isActive())return;
    const message=result.inProgress?'This request is already in progress. Reload wage status before trying again.':result.state==='failed'?'The previous request failed. Reload wage status and review pending items.':result.paid+' salaries paid · '+result.failed+' failed. '+(result.failed?'Review and confirm the remaining pending salaries to retry.':result.additional?'This additional cycle is recorded. A further extra payment requires a new confirmation.':'This month’s recorded salaries cannot be paid again.');
    await renderPayroll(host,{api,isActive});if(!isActive())return;const notice=el('p',message,'pb-message');notice.setAttribute('role','status');host.prepend(notice);
   }catch(error){
    if(!isActive())return;cycleStatus.textContent=error.message+' Reload wage status to check recorded payments before retrying.';submit.textContent='Reload before retrying';
    const reload=el('button','Reload wage status');reload.type='button';reload.onclick=async()=>{reload.disabled=true;try{await renderPayroll(host,{api,isActive});}catch(e){cycleStatus.textContent=e.message;reload.disabled=false;}};cyclePanel.append(reload);
   }
  };
 };
 form.onsubmit=async event=>{event.preventDefault();if(busy||!form.reportValidity())return;busy=true;save.disabled=true;
  const value={enabled:enabled.checked,payDay:Number(day.value),netMinor:Object.fromEntries([...inputs].map(([role,input])=>[role,Math.round(Number(input.value)*100)]))};
  try{await api.request('/api/bank/admin/payroll',{requestId:crypto.randomUUID(),version:data.policy.version,value,reason:reason.value.trim(),confirmed:true});if(isActive())await renderPayroll(host,{api,isActive});}
  catch(error){status.textContent=error.message;save.textContent='Reload before retrying';}
 };
 host.append(el('h3','Recent payroll records'));
 if(!data.records.length){host.append(el('p','No payroll has been posted yet.'));return;}
 const history=el('table',undefined,'pb-ledger'),historyHead=el('thead'),historyHeader=el('tr'),historyBody=el('tbody');
 for(const label of ['Period','Staff member','Net salary · DM','State','Current account'])historyHeader.append(el('th',label));historyHead.append(historyHeader);
 for(const record of data.records){const row=el('tr');for(const value of [record.period+(record.additional?' · Additional':' · Monthly'),record.actor_name,money(record.amount_minor),record.state,record.account_number||'Created when payment posts'])row.append(el('td',String(value)));historyBody.append(row);}
 history.append(historyHead,historyBody);const scroll=el('div',undefined,'pb-ledger-scroll');scroll.append(history);host.append(scroll);
}
