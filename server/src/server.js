import http from 'node:http';
import fs from 'node:fs';
import path from 'node:path';
import { randomBytes, timingSafeEqual } from 'node:crypto';
import { WebSocketServer, WebSocket } from 'ws';

const port = Number(process.env.PORT || 8080);
const root = path.resolve(process.env.WEB_ROOT || '../web');
const ttlMs = Number(process.env.SESSION_TTL_MS || 300000);
const sessions = new Map();
const token = () => randomBytes(24).toString('base64url');
const safeEqual = (a,b) => { const x=Buffer.from(String(a)), y=Buffer.from(String(b)); return x.length===y.length && timingSafeEqual(x,y); };
const send = (ws, type, data={}) => { if (ws.readyState===WebSocket.OPEN) ws.send(JSON.stringify({type,...data})); };
function end(s, reason='Session ended') { if (!s) return; sessions.delete(s.id); for (const ws of [s.receiver,s.phone]) if (ws?.readyState===WebSocket.OPEN) { send(ws,'ended',{reason}); ws.close(1000,reason); } }

const server=http.createServer((req,res)=>{
  const url=new URL(req.url,'http://localhost');
  if(url.pathname==='/health'){res.writeHead(200,{'content-type':'application/json'});res.end(JSON.stringify({ok:true,sessions:sessions.size}));return;}
  const requested=url.pathname==='/'?'index.html':decodeURIComponent(url.pathname.slice(1));
  const file=path.resolve(root,requested);
  if(!file.startsWith(root+path.sep)){res.writeHead(403);res.end();return;}
  fs.readFile(file,(err,body)=>{if(err){res.writeHead(404);res.end('Not found');return;} const ext=path.extname(file); const types={'.html':'text/html; charset=utf-8','.css':'text/css; charset=utf-8','.js':'text/javascript; charset=utf-8','.json':'application/json'};res.writeHead(200,{'content-type':types[ext]||'application/octet-stream','cache-control':'no-store'});res.end(body);});
});
const wss=new WebSocketServer({server,path:'/signal',maxPayload:65536});
wss.on('connection',(ws)=>{
 let session=null, role=null;
 ws.on('message',(raw)=>{let m;try{m=JSON.parse(raw);}catch{return send(ws,'error',{message:'Invalid signaling message'});}
  if(m.type==='create' && !role){const id=token();session={id,secret:token(),receiver:ws,phone:null,created:Date.now(),timer:setTimeout(()=>end(session,'Pairing session expired'),ttlMs)};sessions.set(id,session);role='receiver';send(ws,'created',{sessionId:id,secret:session.secret,expiresAt:session.created+ttlMs});return;}
  if(m.type==='join' && !role){const s=sessions.get(m.sessionId);if(!s||Date.now()-s.created>ttlMs||!safeEqual(s.secret,m.secret))return send(ws,'error',{message:'This QR session is invalid or expired.'}); if(s.phone)return send(ws,'error',{message:'A phone is already paired with this session.'}); clearTimeout(s.timer);s.timer=setTimeout(()=>end(s,'Casting session expired'),4*60*60*1000);s.phone=ws;session=s;role='phone';send(s.receiver,'paired',{device:'Android phone'});send(ws,'joined',{sessionId:s.id});return;}
  if(!session||!role)return send(ws,'error',{message:'Join a valid pairing session first.'});
  if(m.type==='offer'&&role==='phone')send(session.receiver,'offer',{sdp:m.sdp});
  else if(m.type==='answer'&&role==='receiver')send(session.phone,'answer',{sdp:m.sdp});
  else if(m.type==='ice')send(role==='phone'?session.receiver:session.phone,'ice',{candidate:m.candidate});
  else if(m.type==='state')send(role==='phone'?session.receiver:session.phone,'state',{state:m.state});
  else if(m.type==='stop')end(session,'Casting stopped');
 });
 ws.on('close',()=>{if(session){if(role==='receiver')end(session,'Receiver disconnected');else {send(session.receiver,'state',{state:'phone-disconnected'});session.phone=null;session.timer=setTimeout(()=>end(session,'Pairing session expired'),ttlMs);}}});
 ws.on('error',()=>{});
});
server.listen(port,'0.0.0.0',()=>console.log(`QR Cast listening on :${port}; web root ${root}`));
