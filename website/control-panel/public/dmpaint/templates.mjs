const element=(document,tag,text)=>{const node=document.createElement(tag);if(text)node.textContent=text;return node;};
export async function mountPaintTemplates({editor,status,mode,cleanCanvas,document=globalThis.document,fetcher=globalThis.fetch,confirmReplace=globalThis.confirm}){
 const response=await fetcher('/dmpaint/templates.json?mode='+mode,{credentials:'same-origin',cache:'no-store'});
 if(!response.ok)throw Error('The template library could not open. Your drawing is unchanged.');
 const data=await response.json(),panel=element(document,'details');panel.className='paint-library';panel.append(element(document,'summary','Free designs · choose a starting point'));
 const body=element(document,'div');body.className='paint-library-body';const cards=element(document,'div');cards.className='paint-template-cards';const form=element(document,'div');form.className='paint-template-fields';body.append(cards,form);panel.append(body);
 const values={},controls={};
 for(const [name,label,type,value]of [['title','Name','text',mode==='character'?'DESERT TRAVELLER':'YOUR NAME'],['primary','Primary','color','#143E30'],['secondary','Secondary','color','#D7B65D'],['trim','Trim','color','#F3E5B8']]){
  const field=element(document,'label',label),input=element(document,'input');input.type=type;input.value=value;if(type==='text')input.maxLength=40;field.append(input);form.append(field);controls[name]=input;values[name]=()=>input.value;
 }
 if(mode==='character'){
  const field=element(document,'label','Outfit'),select=element(document,'select');for(const [value,label]of [['hood','Desert hood'],['headscarf','Caravan headscarf'],['armour','House armour']]){const option=element(document,'option',label);option.value=value;select.append(option);}field.append(select);form.append(field);controls.outfit=select;values.outfit=()=>select.value;
 }
 let selected=data.templates[0]?.id;const buttons=[];
 const url=id=>{const query=new URLSearchParams({mode,design:id});for(const [key,read]of Object.entries(values))query.set(key,read());return '/dmpaint/template.svg?'+query;};
 const update=()=>{for(const {button,image,id}of buttons){button.setAttribute('aria-pressed',String(id===selected));image.src=url(id);}};
 for(const design of data.templates){const button=element(document,'button'),image=element(document,'img');button.type='button';image.alt='';image.width=96;image.height=96;button.append(image,element(document,'span',design.name));button.onclick=()=>{selected=design.id;update();};cards.append(button);buttons.push({button,image,id:design.id});}
 for(const control of Object.values(controls))control.addEventListener('change',update);
 const apply=element(document,'button','Load design');apply.type='button';form.append(apply);
 apply.onclick=async()=>{
  if(!selected)return;
  if(editor.svgCanvas.getSvgString()!==cleanCanvas&&!confirmReplace('Replace this drawing with the selected design? Download your current artwork first.'))return;
  apply.disabled=true;
  try{const response=await fetcher(url(selected),{credentials:'same-origin',cache:'no-store'});if(!response.ok)throw Error(await response.text());const svg=await response.text();if(editor.svgCanvas.setSvgString(svg)===false)throw Error('The design could not load.');status.textContent='Design loaded. Select its shapes, colours or text to edit. Download SVG to keep an editable copy.';panel.open=false;}
  catch(error){status.textContent=error.message;}finally{apply.disabled=false;}
 };
 update();document.querySelector('#paint-status').before(panel);return panel;
}
