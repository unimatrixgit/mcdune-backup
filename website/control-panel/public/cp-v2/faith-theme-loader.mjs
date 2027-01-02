// The theme is selected by a verified organisation record, never by a user role.
if(typeof document!=='undefined'&&!document.querySelector('link[data-faith-theme]')){
 const link=document.createElement('link');link.rel='stylesheet';link.href=new URL('./faith-theme.css',import.meta.url).href;link.dataset.faithTheme='';document.head.append(link);
}
