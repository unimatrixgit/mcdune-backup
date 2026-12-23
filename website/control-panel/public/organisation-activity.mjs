// Shared display contract for clan, company and political activity adapters.
export function createActivityFeed(items=[],{emptyMessage='No activity has been recorded yet.'}={}){
 const list=document.createElement('ol');list.className='organisation-activity-feed';
 for(const item of items.slice(0,5)){
  if(typeof item.title!=='string'||typeof item.message!=='string'||!Number.isFinite(item.createdAt))continue;
  const row=document.createElement('li'),title=document.createElement('strong'),message=document.createElement('p'),time=document.createElement('time');
  title.textContent=item.title;message.textContent=item.message;const date=new Date(item.createdAt);if(!Number.isFinite(date.getTime()))continue;time.dateTime=date.toISOString();time.textContent=date.toLocaleString('en-GB',{dateStyle:'medium',timeStyle:'short'});row.append(title,message,time);list.append(row);
 }
 if(!list.children.length){const empty=document.createElement('li');empty.textContent=emptyMessage;list.append(empty);}return list;
}
