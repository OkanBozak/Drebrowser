"use strict";
let current=null;
const listener=()=>current ? [current, null] : undefined;
function connect(){
  const port=browser.runtime.connectNative("dre_proxy");
  port.onMessage.addListener(m=>{
    if(!m || !Number.isInteger(m.revision))return;
    current=null;
    if(browser.proxy.onRequest.hasListener(listener))browser.proxy.onRequest.removeListener(listener);
    if(["http","socks"].includes(m.type)&&typeof m.host==="string"&&/^[A-Za-z0-9.-]{1,253}$/.test(m.host)&&Number.isInteger(m.port)&&m.port>=1&&m.port<=65535){
      current={type:m.type,host:m.host,port:m.port};
      if(m.type==="socks")current.proxyDNS=true;
      browser.proxy.onRequest.addListener(listener,{urls:["<all_urls>"]});
    }
    port.postMessage({type:"ack",revision:m.revision,active:!!current});
  });
  port.onDisconnect.addListener(()=>{
    current=null;if(browser.proxy.onRequest.hasListener(listener))browser.proxy.onRequest.removeListener(listener);
  });
  port.postMessage({type:"ready"});
}
if(browser.proxy && browser.proxy.onRequest)connect();
