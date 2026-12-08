"use strict";
let current=null, retry=null, attempts=0;
// Do not explicitly request direct fallback. This is not a kill switch.
const listener=()=>current ? [current] : undefined;
function clear(){
  current=null;
  if(browser.proxy.onRequest.hasListener(listener))browser.proxy.onRequest.removeListener(listener);
}
function schedule(){
  if(retry!==null || attempts>=8)return;
  retry=setTimeout(()=>{retry=null;connect();},Math.min(1000*2**attempts++,15000));
}
function connect(){
  let port;
  try{port=browser.runtime.connectNative("dre_proxy");}catch(e){schedule();return;}
  port.onMessage.addListener(m=>{
    if(!m || !Number.isInteger(m.revision))return;
    if(m.type==='measure'){measure(port,m.revision);return;}
    attempts=0;
    try {
      clear();
      if(["http","socks"].includes(m.type)&&typeof m.host==="string"&&/^[A-Za-z0-9.-]{1,253}$/.test(m.host)&&Number.isInteger(m.port)&&m.port>=1&&m.port<=65535){
        current={type:m.type,host:m.host,port:m.port};
        if(m.type==="socks")current.proxyDNS=true;
        browser.proxy.onRequest.addListener(listener,{urls:["<all_urls>"]});
      }
      port.postMessage({type:"ack",revision:m.revision,active:!!current});
    } catch(e) {
      clear();
      port.postMessage({type:"ack",revision:m.revision,active:false,error:"Proxy ayarı uygulanamadı"});
    }
  });
  port.onDisconnect.addListener(()=>{clear();schedule();});
  try{port.postMessage({type:"ready"});}catch(e){schedule();}
}
if(browser.proxy && browser.proxy.onRequest)connect();

async function measure(port, revision) {
  const selected=current;
  const controller=new AbortController();
  const timeout=setTimeout(()=>controller.abort(),12000);
  try {
    const response=await fetch("https://api64.ipify.org/?format=json",{cache:"no-store",credentials:"omit",redirect:"error",signal:controller.signal});
    if(!response.ok)throw Error("HTTP");
    const reader=response.body.getReader();let size=0;const decoder=new TextDecoder();let body="";
    while(true){const {done,value}=await reader.read();if(done)break;size+=value.length;if(size>2048){await reader.cancel();throw Error("size");}body+=decoder.decode(value,{stream:true});}
    body+=decoder.decode();
    const ip=JSON.parse(body).ip;
    if(typeof ip!=="string"||ip.length>45||!/^[0-9a-fA-F:.]+$/.test(ip)||(!ip.includes(".")&&!ip.includes(":")))throw Error("ip");
    if(current!==selected)throw Error("connection changed");
    port.postMessage({type:"measurement",revision,ip});
  }catch(e){try{port.postMessage({type:"measurement",revision,error:"IP ölçümü başarısız"});}catch(_){}}
  finally{clearTimeout(timeout);}
}
