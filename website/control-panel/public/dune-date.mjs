// DuneRealms display convention: civil year 2026 = 10,191 A.G.
// Not a canonical Earth-calendar conversion. Operational timestamps stay UTC.
const calendar=new Intl.DateTimeFormat('en-GB',{timeZone:'Europe/Brussels',year:'numeric',month:'2-digit',day:'2-digit'});
export function formatDuneDate(value){
 const time=Number(value);if(!Number.isFinite(time)||time<=0)return 'Date not recorded';
 const parts=Object.fromEntries(calendar.formatToParts(new Date(time)).filter(p=>p.type!=='literal').map(p=>[p.type,p.value]));
 return parts.day+'.'+parts.month+'.'+(Number(parts.year)+8165).toLocaleString('en-GB')+' A.G.';
}
