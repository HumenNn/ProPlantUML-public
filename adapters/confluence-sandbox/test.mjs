import { spawn } from "node:child_process";
import assert from "node:assert/strict";
import { once } from "node:events";
import { mkdtemp,readFile,rm } from "node:fs/promises";
import { join } from "node:path";
import { tmpdir } from "node:os";
import { setTimeout as delay } from "node:timers/promises";

const data=await mkdtemp(join(tmpdir(),"ppu-macro-"));
const children=new Set();
let socket;
async function waitFor(get,label) {
  for(let i=0;i<140;i++){
    try {const value=await get(); if(value)return value;}
    catch(error){if(!["ENOENT","ECONNREFUSED"].includes(error.code ?? error.cause?.code))throw error;}
    await delay(50);
  }
  throw new Error("Timeout: "+label);
}
function launch(command,args) {
  const child=spawn(command,args,{stdio:["ignore","pipe","inherit"]});
  children.add(child); child.once("exit",()=>children.delete(child));
  return child;
}
async function host() {
  const java=launch("sh",["adapters/confluence-sandbox/run.sh",join(data,"storage"),"0"]);
  const [message]=await Promise.race([once(java.stdout,"data"),once(java,"exit").then(([code])=>{throw new Error("Host exited "+code);})]);
  return {java,url:message.toString().match(/http:\/\/127\.0\.0\.1:[0-9]+/)?.[0]};
}
async function stop(child){
  const done=once(child,"exit");child.kill();await done;
}

try{
  let {java,url}=await host();
  const chrome=process.env.PROPLANTUML_TEST_CHROME ?? "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome";
  const profile=join(data,"chrome");
  launch(chrome,["--headless=new","--disable-background-networking","--no-first-run","--no-default-browser-check",
    "--remote-debugging-port=0","--user-data-dir="+profile,"about:blank"]).stdout.resume();
  const port=Number((await waitFor(()=>readFile(join(profile,"DevToolsActivePort"),"utf8"),"Chrome")).split("\n")[0]);
  const tabs=await (await fetch("http://127.0.0.1:"+port+"/json/list")).json();
  socket=new WebSocket(tabs.find(tab=>tab.type==="page").webSocketDebuggerUrl);
  await once(socket,"open");
  let next=0;
  function rpc(method,params){
    const id=++next;
    const pending=Promise.withResolvers();
    const receive=({data})=>{
      const response=JSON.parse(data);
      if(response.id!==id)return;
      socket.removeEventListener("message",receive);
      if(response.error)pending.reject(new Error(response.error.message));else pending.resolve(response.result);
    };
    socket.addEventListener("message",receive);socket.send(JSON.stringify({id,method,params}));
    return pending.promise;
  }
  async function evalUi(expression){
    const answer=await rpc("Runtime.evaluate",{expression,returnByValue:true});
    if(answer.exceptionDetails)throw new Error(answer.exceptionDetails.exception?.description ?? answer.exceptionDetails.text);
    return answer.result.value;
  }
  const checkButton=()=>evalUi('document.querySelector("#edit") && !document.querySelector("#edit").disabled');
  const currentImage=revision=>evalUi(`document.querySelector("#image")?.src.includes("/revisions/${revision}/") && document.querySelector("#image").naturalWidth>0`);
  await rpc("Page.navigate",{url});
  await waitFor(checkButton,"insert macro");
  await evalUi('document.querySelector("#edit").click()');
  assert.equal(await evalUi('document.querySelector("#dialog").open'),true);
  const source="@startuml\nstart\n:Review first;\nstop\n@enduml\n";
  await evalUi(`document.querySelector("#source").value=${JSON.stringify(source)};document.querySelector("#save").click()`);
  await waitFor(()=>currentImage(1),"saved PNG");
  const one=await (await fetch(url+"/api/v1/page")).json();
  assert.equal(one.sheets[0].source,source);
  await stop(java);
  ({java,url}=await host());
  await rpc("Page.navigate",{url});
  await waitFor(()=>currentImage(1),"PNG after process restart");
  await evalUi('document.querySelector("#edit").click()');
  assert.equal(await evalUi('document.querySelector("#source").value'),source);
  await evalUi('document.querySelector("#source").value="bad";document.querySelector("#save").click()');
  await waitFor(()=>evalUi('document.querySelector("#edit-status").textContent.startsWith("Проверьте")'),"invalid source diagnostic");
  assert.equal(await evalUi('document.querySelector("#dialog").open'),true);
  await evalUi(`document.querySelector("#source").value=${JSON.stringify(source.replace("first","second"))};document.querySelector("#save").click()`);
  await waitFor(()=>currentImage(2),"replacement revision");
  assert.equal((await (await fetch(url+"/api/v1/revisions/1")).json()).sheets[0].source,source);
  const stale=await fetch(url+"/api/v1/page",{method:"POST",headers:{Origin:url,"If-Match":'"1"',"Content-Type":"application/json"},body:JSON.stringify(one)});
  assert.equal(stale.status,409);
  await evalUi('document.querySelector("#edit").click();document.querySelector("#source").value="discard";document.querySelector("#cancel").click()');
  await rpc("Page.reload",{});
  await waitFor(()=>currentImage(2),"still saved after cancel");
  await evalUi('document.querySelector("#edit").click()');
  assert.equal(await evalUi('document.querySelector("#source").value'),source.replace("first","second"));
  console.log("OK: browser macro insert, preview, process restart, reopen, validation, new revision, conflict and cancel");
}finally{
  socket?.close();
  await Promise.all([...children].map(stop));
  await rm(data,{recursive:true,force:true});
}
