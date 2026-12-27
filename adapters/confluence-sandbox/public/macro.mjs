const $ = id => document.getElementById(id);
const template = "@startuml\nstart\n:Проверить заявку;\nstop\n@enduml\n";
let head = 0, version = 0, displayed, draft, draftBase, sheetIndex = 0, saving = false;

function options(select, values, active) {
  select.replaceChildren(...values.map(([id,text])=>new Option(text,id)));
  select.value=String(active);
}

async function body(response) {
  if(!response.ok)throw new Error(await response.text());
  return {content:await response.json(),revision:Number(response.headers.get("ETag")?.replaceAll('"',""))};
}

async function openPage(target) {
  const {content,revision}=await body(await fetch(target?"/api/v1/revisions/"+target:"/api/v1/page"));
  if(!target)head=revision;
  version=revision;
  displayed=content;
  $("macro-name").textContent=content.title;
  options($("revision"),Array.from({length:head},(_,i)=>[head-i,head-i]),version);
  options($("sheet"),content.sheets.map(s=>[s.id,s.name]),content.sheets[0].id);
  $("version-control").hidden=head<2;
  $("sheet-control").hidden=content.sheets.length<2;
  $("edit").disabled=version!==head;
  $("edit").textContent=version===0?"Вставить диаграмму":"Редактировать";
  $("empty").hidden=version!==0;
  renderImage();
  $("status").textContent=version?"Сохранённая версия "+version:"";
}

function renderImage() {
  const image=$("image");
  image.hidden=version===0;
  if(version===0){image.removeAttribute("src");return;}
  image.src="/api/v1/revisions/"+version+"/images/"+encodeURIComponent($("sheet").value);
  image.alt=displayed.title;
}

function readFields() {
  draft.title=$("title").value;
  draft.sheets[sheetIndex].source=$("source").value;
}

function showFields() {
  $("title").value=draft.title;
  options($("edit-sheet"),draft.sheets.map((sheet,i)=>[i,sheet.name]),sheetIndex);
  $("source").value=draft.sheets[sheetIndex].source;
  $("add-sheet").disabled=draft.sheets.length>=6 || saving;
}

$("edit").addEventListener("click",()=>{
  draft=structuredClone(displayed);
  if(version===0)draft.sheets[0].source=template;
  draftBase=version;
  sheetIndex=0;
  $("edit-status").textContent="";
  showFields();
  $("dialog").showModal();
});
$("cancel").addEventListener("click",()=>{if(!saving)$("dialog").close();});
$("dialog").addEventListener("cancel",event=>{if(saving)event.preventDefault();});
$("edit-sheet").addEventListener("change",()=>{
  readFields();
  sheetIndex=Number($("edit-sheet").value);
  showFields();
});
$("add-sheet").addEventListener("click",()=>{
  readFields();
  if(draft.sheets.length>=6)return;
  draft.sheets.push({id:"sheet-"+crypto.randomUUID(),name:"Лист "+(draft.sheets.length+1),source:template,anchors:[],links:[]});
  sheetIndex=draft.sheets.length-1;
  showFields();
});
$("form").addEventListener("submit",async event=>{
  event.preventDefault();
  if(saving)return;
  saving=true;
  const fields=["title","source","edit-sheet","add-sheet","cancel","save"];
  readFields();
  for(const id of fields)$(id).disabled=true;
  $("edit-status").textContent="Сохраняю диаграмму…";
  try{
    await body(await fetch("/api/v1/page",{method:"POST",
      headers:{"Content-Type":"application/json","If-Match":'"'+draftBase+'"'},body:JSON.stringify(draft)}));
    $("dialog").close();
    await openPage();
  }catch(error){
    const target=$("dialog").open?$("edit-status"):$("status");
    target.textContent=error.message;
  }finally{
    saving=false;
    for(const id of fields)$(id).disabled=false;
    $("add-sheet").disabled=draft.sheets.length>=6;
  }
});
$("sheet").addEventListener("change",renderImage);
$("revision").addEventListener("change",async()=>{
  $("revision").disabled=true;
  $("edit").disabled=true;
  try{await openPage(Number($("revision").value));}
  catch(error){$("status").textContent=error.message;$("revision").value=String(version);$("edit").disabled=version!==head;}
  finally{$("revision").disabled=false;}
});
openPage().catch(error=>$("status").textContent=error.message);
