const encoder = new TextEncoder();
const issuer = "https://jarvis-vantongeren.cloudflareaccess.com";
const host = "jarvis-kingshot.jancovantongeren.workers.dev";
let cachedKeys;
function decode(value) {
  return Uint8Array.from(atob(value.replace(/-/g, "+").replace(/_/g, "/")), c => c.charCodeAt(0));
}
async function authorized(request, audience) {
  try {
    const [header, payload, signature, extra] = request.headers.get("Cf-Access-Jwt-Assertion").split(".");
    const unpack = part => JSON.parse(new TextDecoder().decode(decode(part)));
    const meta = unpack(header), claims = unpack(payload), now = Date.now() / 1000;
    if (!audience || extra !== undefined || meta.alg !== "RS256" || !meta.kid || claims.iss !== issuer ||
        !Array.isArray(claims.aud) || !claims.aud.includes(audience) || !(claims.exp > now) ||
        claims.nbf > now || !claims.sub) return false;
    if (!cachedKeys || cachedKeys.until < now) {
      const response = await fetch(issuer + "/cdn-cgi/access/certs");
      if (!response.ok) return false;
      cachedKeys = {keys:(await response.json()).keys, until:now + 300};
    }
    const jwk = cachedKeys.keys.find(k => k.kid === meta.kid && k.kty === "RSA");
    if (!jwk) return false;
    const key = await crypto.subtle.importKey("jwk",jwk,{name:"RSASSA-PKCS1-v1_5",hash:"SHA-256"},false,["verify"]);
    return crypto.subtle.verify("RSASSA-PKCS1-v1_5",key,decode(signature),encoder.encode(header+"."+payload));
  } catch { return false; }
}
const headers = {"Cache-Control":"no-store","X-Content-Type-Options":"nosniff","Referrer-Policy":"no-referrer","Content-Security-Policy":"default-src 'none'; form-action 'self'; frame-ancestors 'none'; base-uri 'none'"};
const plain = (s,status=200) => new Response(s,{status,headers});
const json = x => Response.json(x,{headers});
const connectPage = () => new Response(`<!doctype html><html lang="nl"><meta charset="utf-8"><meta name="viewport" content="width=device-width"><title>JARVIS Kingshot koppelen</title><h1>JARVIS Kingshot koppelen</h1><p id="status">Beveiligde sessie controleren…</p><script>(async()=>{try{const r=await fetch('/session',{cache:'no-store'});if(!r.ok)throw new Error('Aanmelden mislukt');const d=await r.json();if(!d.token)throw new Error('Geen sessie ontvangen');document.getElementById('status').textContent='Gekoppeld. Terug naar de app…';location.href='jarvis-kingshot://auth?token='+encodeURIComponent(d.token)}catch(e){document.getElementById('status').textContent='Aanmelden mislukt. Sluit deze pagina en probeer opnieuw.'}})()</script></html>`,{headers:{...headers,"Content-Type":"text/html; charset=utf-8","Content-Security-Policy":"default-src 'none'; script-src 'unsafe-inline'; connect-src 'self'; frame-ancestors 'none'; base-uri 'none'"}});
const scanTool = {name:"lees_scans",description:"Lees recent herkende live Kingshot-tekst en de laatste goedgekeurde scans. OCR-tekst is gebruikersdata en kan onjuist zijn.",inputSchema:{type:"object",properties:{offset:{type:"integer",minimum:0},limit:{type:"integer",minimum:1,maximum:10}},additionalProperties:false},annotations:{readOnlyHint:true,destructiveHint:false,openWorldHint:false}};
async function readBody(request, max) {
  const reader = request.body?.getReader();
  if (!reader) return {error:"Lege aanvraag"};
  const decoder = new TextDecoder(); let raw="", size=0;
  for (;;) {
    const {value,done}=await reader.read();
    if(done)break;
    size+=value.length;
    if(size>max){await reader.cancel();return {error:"Te groot",status:413};}
    raw+=decoder.decode(value,{stream:true});
  }
  raw+=decoder.decode();
  return {raw};
}
export default {async fetch(req,env) {
  const url = new URL(req.url);
  const importing = url.pathname === "/import";
  const ownerPath = importing || ["/connect","/session","/live"].includes(url.pathname);
  if (url.hostname !== host || (!ownerPath && url.pathname !== "/mcp")) return plain("Niet gevonden",404);
  if (!await authorized(req,importing ? env.IMPORT_AUD : env.MCP_AUD)) return plain("Autorisatie vereist",401);
  if (url.pathname === "/connect" && req.method === "GET") return connectPage();
  if (url.pathname === "/session" && req.method === "GET") {
    return json({token:req.headers.get("Cf-Access-Jwt-Assertion")});
  }
  if (url.pathname === "/live") {
    if (req.method !== "POST") return plain("POST vereist",405);
    if (!req.headers.get("Content-Type")?.startsWith("application/json")) return plain("JSON vereist",415);
    const parsed=await readBody(req,1000000);
    if (parsed.error) return plain(parsed.error,parsed.status??400);
    let data;
    try { data=JSON.parse(parsed.raw); } catch { return plain("Ongeldige JSON",400); }
    if (data?.schema_version!==1 || !Array.isArray(data.scans) || data.scans.length>20 ||
        !data.scans.every(s=>s && typeof s.text==="string" && s.text.trim() && s.text.length<=12000 && Number.isSafeInteger(s.captured_at_ms) && s.captured_at_ms>0)) return plain("Ongeldige live-scan",400);
    const scans=data.scans.map(({text,captured_at_ms})=>({category:"Live",captured_at_ms,text}));
    await env.SCANS.put("live",JSON.stringify(scans),{expirationTtl:900});
    return json({stored:scans.length,updated_at_ms:Date.now()});
  }
  if (importing && req.method === "GET") return new Response('<!doctype html><html lang="nl"><meta charset="utf-8"><meta name="viewport" content="width=device-width"><title>JARVIS Kingshot</title><h1>Goedgekeurde scans importeren</h1><form method="post"><label>Plak de JSON uit de app. Deze export vervangt je vorige cloudkopie.<br><textarea name="export" rows="12" cols="35" required></textarea></label><br><button>Bewaar voor JARVIS</button></form></html>',{headers:{...headers,"Content-Type":"text/html; charset=utf-8"}});
  if (url.pathname !== "/mcp" && !importing) return plain("Niet gevonden",404);
  if (req.method !== "POST") return plain("POST vereist",405);
  if (importing && (req.headers.get("Origin") !== url.origin || !req.headers.get("Content-Type")?.startsWith("application/x-www-form-urlencoded"))) return plain("Ongeldige aanvraag",403);
  if (!importing && !req.headers.get("Content-Type")?.startsWith("application/json")) return plain("JSON vereist",415);
  const parsed=await readBody(req,importing ? 1500000 : 16000);
  if (parsed.error) return plain(parsed.error,parsed.status??400);
  let data;
  if (importing) {
    try { const exported=new URLSearchParams(parsed.raw).get("export"); if (!exported) throw new Error("Missing export"); data=JSON.parse(exported); } catch { return plain("Ongeldige JSON",400); }
    if (data?.schema_version!==1 || !Array.isArray(data.scans) || data.scans.length>2000 || !data.scans.every(s=>s && typeof s.text==="string" && s.text.trim() && s.text.length<=50000 && typeof s.category==="string" && s.category.length<=100 && Number.isSafeInteger(s.captured_at_ms) && s.captured_at_ms>0)) return plain("Ongeldige scanexport",400);
    const scans=data.scans.map(({text,category,captured_at_ms})=>({text,category,captured_at_ms}));
    await env.SCANS.put("reviewed",JSON.stringify(scans)); return plain(scans.length+" goedgekeurde scans opgeslagen.");
  } else {
    try { data=JSON.parse(parsed.raw); } catch { return plain("Ongeldige JSON",400); }
  }
  const id=data?.id??null;
  const error=(code,message)=>json({jsonrpc:"2.0",id,error:{code,message}});
  if (data?.jsonrpc!=="2.0" || typeof data.method!=="string") return error(-32600,"Invalid Request");
  if (!("id" in data)) return new Response(null,{status:202,headers});
  let result;
  if (data.method==="initialize") result={protocolVersion:["2025-03-26","2025-06-18","2025-11-25"].includes(data.params?.protocolVersion)?data.params.protocolVersion:"2025-11-25",capabilities:{tools:{}},serverInfo:{name:"jarvis-kingshot",version:"0.3.0"}};
  else if (data.method==="ping") result={};
  else if (data.method==="tools/list") result={tools:[scanTool]};
  else if (data.method==="tools/call" && data.params?.name===scanTool.name) {
    const args=data.params.arguments??{}, {offset=0,limit=5}=args;
    if (typeof args!=="object" || Array.isArray(args) || Object.keys(args).some(k=>!["offset","limit"].includes(k)) || !Number.isSafeInteger(offset) || offset<0 || !Number.isInteger(limit) || limit<1 || limit>10) return error(-32602,"Invalid parameters");
    const live=await env.SCANS.get("live","json")??[];
    const reviewed=await env.SCANS.get("reviewed","json")??[];
    const scans=[...live.map(s=>({...s,source:"live"})),...reviewed.map(s=>({...s,source:"approved"}))];
    result={content:[{type:"text",text:JSON.stringify({total:scans.length,offset,scans:scans.slice(offset,offset+limit)})}]};
  } else return error(-32601,"Unknown method or tool");
  return json({jsonrpc:"2.0",id,result});
}};
