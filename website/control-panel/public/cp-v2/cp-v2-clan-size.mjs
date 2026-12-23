if(parent!==window)document.documentElement.classList.add('dune-embedded');
const referrerOrigin=(()=>{try{return new URL(document.referrer).origin;}catch{return '';}})();
const outer=['https://clans.dunerealms.com','https://www.dunerealms.com'].includes(referrerOrigin)?referrerOrigin:'https://clans.dunerealms.com';
let queued=false,last=0;function measure(){queued=false;if(parent===window)return;const height=Math.ceil(Math.max(document.body.scrollHeight,document.body.getBoundingClientRect().height))+2;if(height!==last&&height>=100&&height<=200000){last=height;parent.postMessage({type:'dune-embed-size',height},outer);}}
function schedule(){if(!queued){queued=true;requestAnimationFrame(measure);}}
new ResizeObserver(schedule).observe(document.body);window.addEventListener('message',event=>{if(event.source===parent&&event.origin===outer&&event.data?.type==='dune-embed-measure')schedule();});schedule();
