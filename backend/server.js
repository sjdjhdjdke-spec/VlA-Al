import 'dotenv/config';
import express from 'express';
import helmet from 'helmet';
import cors from 'cors';
import rateLimit from 'express-rate-limit';
import multer from 'multer';
const app=express(); app.disable('x-powered-by'); app.set('trust proxy',1);
app.use(helmet({crossOriginResourcePolicy:{policy:'cross-origin'}}));
app.use(cors({origin:true,methods:['GET','POST','OPTIONS'],allowedHeaders:['Content-Type']}));
app.use(express.json({limit:'1mb'}));
const PORT=Number(process.env.PORT||8080), KEY=process.env.GEMINI_API_KEY||'', MODEL=process.env.GEMINI_MODEL||'gemini-3.5-flash-lite';
const limiter=rateLimit({windowMs:60000,limit:20,standardHeaders:'draft-7',legacyHeaders:false});
const upload=multer({storage:multer.memoryStorage(),limits:{fileSize:20*1024*1024,files:1},fileFilter:(_r,f,cb)=>{const ok=['image/jpeg','image/png','image/webp','application/pdf','text/plain','text/csv'].includes(f.mimetype);cb(ok?null:new Error('Supported files: JPG, PNG, WEBP, PDF, TXT and CSV.'),ok);}});
function publicError(status){if(status===401||status===403)return 'Gemini API key rejected. Check GEMINI_API_KEY on the server.';if(status===404)return 'Gemini model unavailable. Check GEMINI_MODEL.';if(status===429)return 'Free Gemini quota exhausted temporarily. Try later.';return 'AI request failed. Please try again.';}
async function generate(parts){
 if(!KEY)throw Object.assign(new Error('GEMINI_API_KEY is missing on server.'),{status:503});
 const url='https://generativelanguage.googleapis.com/v1beta/models/'+encodeURIComponent(MODEL)+':generateContent';
 const r=await fetch(url,{method:'POST',headers:{'Content-Type':'application/json','x-goog-api-key':KEY},body:JSON.stringify({systemInstruction:{parts:[{text:'You are VIA AI, a friendly, capable assistant. Answer in the language the user uses. Help with general questions, writing, reasoning and programming. Give practical accurate code and explain setup. Do not invent facts.'}]},contents:[{role:'user',parts}],generationConfig:{temperature:0.7,maxOutputTokens:4096}}),signal:AbortSignal.timeout(90000)});
 const d=await r.json().catch(()=>({})); if(!r.ok)throw Object.assign(new Error(d?.error?.message||'Gemini request failed'),{status:r.status});
 const answer=(d.candidates||[]).flatMap(c=>c.content?.parts||[]).map(p=>p.text||'').join('').trim();if(!answer)throw Object.assign(new Error('No text response'),{status:502});return answer;
}
app.get('/health',(_q,s)=>s.json({ok:true,service:'VIA AI API',provider:'Gemini',ai:KEY?'configured':'missing_api_key',model:MODEL,chatAvailable:!!KEY}));
app.post('/api/chat',limiter,async(q,s)=>{try{const m=String(q.body?.message||'').trim();if(!m||m.length>12000)return s.status(400).json({error:'Message must contain 1 to 12,000 characters.'});s.json({answer:await generate([{text:m}]),model:MODEL,provider:'Gemini'});}catch(e){console.error('[VIA chat]',e);s.status(e.status||500).json({error:publicError(e.status)});}});
app.post('/api/analyze',limiter,upload.single('file'),async(q,s)=>{try{if(!q.file)return s.status(400).json({error:'Choose a supported file.'});const p=String(q.body?.prompt||'Analyze this file and explain its important details.').slice(0,8000);const parts=[{text:p},{inline_data:{mime_type:q.file.mimetype,data:q.file.buffer.toString('base64')}}];s.json({answer:await generate(parts),model:MODEL,provider:'Gemini'});}catch(e){console.error('[VIA analyze]',e);s.status(e.status||500).json({error:publicError(e.status)});}});
app.use((e,_q,s,_n)=>s.status(e instanceof multer.MulterError?413:400).json({error:e.message||'Invalid request.'}));
const server=app.listen(PORT,'0.0.0.0',()=>console.log('VIA AI Gemini API listening on '+PORT));server.requestTimeout=120000;server.headersTimeout=130000;
