import 'dotenv/config';
import express from 'express';
import helmet from 'helmet';
import cors from 'cors';
import rateLimit from 'express-rate-limit';
import bcrypt from 'bcryptjs';
import jwt from 'jsonwebtoken';
import OpenAI, { toFile } from 'openai';
import multer from 'multer';
import pg from 'pg';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const app=express();
app.disable('x-powered-by');
app.set('trust proxy', 1);
app.use(helmet({crossOriginResourcePolicy:{policy:'cross-origin'}}));
app.use(cors({origin:true,methods:['GET','POST','OPTIONS'],allowedHeaders:['Content-Type','Authorization']}));
app.use(express.json({limit:'1mb'}));

const PORT=Number(process.env.PORT||8080);
const JWT_SECRET=process.env.JWT_SECRET||'';
const MODEL=process.env.OPENAI_MODEL||'gpt-4.1-mini';
const ai=process.env.OPENAI_API_KEY?new OpenAI({apiKey:process.env.OPENAI_API_KEY,timeout:90000,maxRetries:2}):null;
const pool=process.env.DATABASE_URL?new pg.Pool({
  connectionString:process.env.DATABASE_URL,
  ssl:process.env.PGSSL==='true'?{rejectUnauthorized:false}:undefined,
  max:5,
  idleTimeoutMillis:30000,
  connectionTimeoutMillis:10000
}):null;

const db=async(sql,args=[])=>{
  if(!pool) throw new Error('Account database is not configured. Chat without signing in is still available.');
  return pool.query(sql,args);
};
const upload=multer({
  storage:multer.memoryStorage(),
  limits:{fileSize:25*1024*1024,files:1},
  fileFilter:(_req,file,cb)=>{
    const allowed=new Set([
      'image/jpeg','image/png','image/webp','video/mp4','application/pdf',
      'text/plain','text/markdown','text/csv',
      'application/vnd.openxmlformats-officedocument.wordprocessingml.document',
      'application/vnd.openxmlformats-officedocument.presentationml.presentation',
      'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet'
    ]);
    if(allowed.has(file.mimetype)) cb(null,true);
    else cb(new Error('Unsupported file type. Use JPG, PNG, WEBP, MP4, PDF, TXT, CSV, DOCX, PPTX or XLSX.'));
  }
});
const chatLimiter=rateLimit({windowMs:60000,limit:30,standardHeaders:'draft-7',legacyHeaders:false,message:{error:'Too many messages. Please wait a moment and try again.'}});
const uploadLimiter=rateLimit({windowMs:60000,limit:6,standardHeaders:'draft-7',legacyHeaders:false,message:{error:'Too many uploads. Please wait a moment and try again.'}});
const authLimiter=rateLimit({windowMs:900000,limit:10,standardHeaders:'draft-7',legacyHeaders:false,message:{error:'Too many account attempts. Please try again later.'}});

function makeToken(user){
  if(!JWT_SECRET) throw new Error('Account sign-in is not configured on this server yet.');
  return jwt.sign({id:user.id,email:user.email},JWT_SECRET,{expiresIn:'7d'});
}
function optionalUser(req){
  const value=(req.headers.authorization||'').replace(/^Bearer\s+/i,'');
  if(!value||!JWT_SECRET)return null;
  try{return jwt.verify(value,JWT_SECRET);}catch{return null;}
}
function safeError(error){
  console.error('[VIA API]',error?.stack||error);
  if(error?.status===401||error?.code==='invalid_api_key')return 'AI provider rejected the server API key. Check OPENAI_API_KEY in server settings.';
  if(error?.status===429)return 'The AI service is busy or its API quota is exhausted. Check API billing and limits.';
  if(error?.status===404)return 'The configured AI model is not available to this API account. Check OPENAI_MODEL.';
  if(error?.code==='ENOTFOUND'||error?.code==='ECONNREFUSED')return 'The AI provider could not be reached. Try again shortly.';
  return process.env.NODE_ENV==='development'?(error?.message||'Unknown server error'):'The AI request failed. Please try again.';
}

const here=path.dirname(fileURLToPath(import.meta.url));
if(pool){
  await pool.query("CREATE TABLE IF NOT EXISTS users (id BIGSERIAL PRIMARY KEY,email TEXT UNIQUE NOT NULL,password_hash TEXT NOT NULL,role TEXT NOT NULL DEFAULT 'user' CHECK (role IN ('user','admin')),plan TEXT NOT NULL DEFAULT 'free' CHECK (plan IN ('free','pro','premium')),active BOOLEAN NOT NULL DEFAULT TRUE,created_at TIMESTAMPTZ NOT NULL DEFAULT NOW())");
  await pool.query("CREATE TABLE IF NOT EXISTS usage_events (id BIGSERIAL PRIMARY KEY,user_id BIGINT REFERENCES users(id) ON DELETE CASCADE,created_at TIMESTAMPTZ NOT NULL DEFAULT NOW())");
  await pool.query('CREATE INDEX IF NOT EXISTS usage_events_user_created_idx ON usage_events(user_id,created_at DESC)');
}
app.get('/health',async(_req,res)=>{
  let database='not_configured';
  if(pool){try{await pool.query('SELECT 1');database='connected';}catch{database='error';}}
  res.status(200).json({
    ok:Boolean(ai),
    service:'VIA AI API',
    ai:ai?'configured':'missing_api_key',
    model:MODEL,
    database,
    chatAvailable:Boolean(ai)
  });
});

app.post('/api/auth/register',authLimiter,async(req,res)=>{
  try{
    if(!pool||!JWT_SECRET)return res.status(503).json({error:'Account service is not configured. You can still use chat without an account.'});
    const email=String(req.body?.email||'').trim().toLowerCase();
    const password=String(req.body?.password||'');
    if(!/^\S+@\S+\.\S+$/.test(email)||password.length<10)return res.status(400).json({error:'Enter a valid email and a password with at least 10 characters.'});
    const hash=await bcrypt.hash(password,12);
    const result=await db("INSERT INTO users(email,password_hash,role) VALUES($1,$2,'user') RETURNING id,email,plan,active",[email,hash]);
    const user=result.rows[0];
    res.status(201).json({token:makeToken(user),user});
  }catch(error){
    if(error.code==='23505')return res.status(409).json({error:'An account with this email already exists.'});
    res.status(500).json({error:safeError(error)});
  }
});

app.post('/api/auth/login',authLimiter,async(req,res)=>{
  try{
    if(!pool||!JWT_SECRET)return res.status(503).json({error:'Account service is not configured. You can still use chat without an account.'});
    const email=String(req.body?.email||'').trim().toLowerCase();
    const password=String(req.body?.password||'');
    const result=await db('SELECT id,email,password_hash,plan,active FROM users WHERE email=$1',[email]);
    const user=result.rows[0];
    if(!user||!user.active||!await bcrypt.compare(password,user.password_hash))return res.status(401).json({error:'Email or password is incorrect.'});
    res.json({token:makeToken(user),user:{id:user.id,email:user.email,plan:user.plan}});
  }catch(error){res.status(500).json({error:safeError(error)});}
});

async function checkAccount(req){
  const user=optionalUser(req);
  if(!user)return null;
  if(!pool)throw new Error('Account database is unavailable. Sign out and retry chat, or configure DATABASE_URL.');
  const result=await db('SELECT id,active,plan FROM users WHERE id=$1',[user.id]);
  const row=result.rows[0];
  if(!row||!row.active)throw Object.assign(new Error('This account is disabled.'),{status:403});
  const dailyLimit=row.plan==='premium'?1000:row.plan==='pro'?300:30;
  const used=await db("SELECT COUNT(*)::int AS n FROM usage_events WHERE user_id=$1 AND created_at>NOW()-INTERVAL '1 day'",[user.id]);
  if(used.rows[0].n>=dailyLimit)throw Object.assign(new Error('Daily message limit reached for this plan.'),{status:429});
  await db('INSERT INTO usage_events(user_id) VALUES($1)',[user.id]);
  return row;
}

app.post('/api/chat',chatLimiter,async(req,res)=>{
  try{
    if(!ai)return res.status(503).json({error:'AI service is not configured. Add OPENAI_API_KEY to the backend environment.'});
    const message=String(req.body?.message||'').trim();
    if(!message||message.length>12000)return res.status(400).json({error:'Message must contain between 1 and 12,000 characters.'});
    await checkAccount(req);
    const response=await ai.responses.create({
      model:MODEL,
      instructions:'You are VIA AI, a capable, friendly, accurate general-purpose assistant. Answer the user directly in the language they use. Help with explanations, writing, reasoning, and programming. For code, provide practical, complete examples and explain important setup steps. If you are unsure, say so rather than inventing facts.',
      input:message
    });
    const answer=String(response.output_text||'').trim();
    if(!answer)throw new Error('The AI provider returned an empty response.');
    res.json({answer,model:MODEL});
  }catch(error){
    const status=error.status===403||error.status===429?error.status:500;
    res.status(status).json({error:safeError(error)});
  }
});

app.post('/api/analyze',uploadLimiter,upload.single('file'),async(req,res)=>{
  try{
    if(!ai)return res.status(503).json({error:'AI service is not configured. Add OPENAI_API_KEY to the backend environment.'});
    const file=req.file;
    if(!file)return res.status(400).json({error:'Choose a file to analyze.'});
    await checkAccount(req);
    const prompt=String(req.body?.prompt||'Analyze this attachment and explain its important details.').slice(0,8000);
    let response;
    if(file.mimetype.startsWith('image/')){
      const data='data:'+file.mimetype+';base64,'+file.buffer.toString('base64');
      response=await ai.responses.create({model:process.env.OPENAI_VISION_MODEL||MODEL,input:[{role:'user',content:[{type:'input_text',text:prompt},{type:'input_image',image_url:data,detail:'high'}]}]});
    }else if(file.mimetype==='video/mp4'){
      const uploaded=await ai.files.create({file:await toFile(file.buffer,file.originalname,{type:file.mimetype}),purpose:'user_data'});
      try{
        const videoModel=process.env.OPENAI_VIDEO_MODEL;
        if(!videoModel)throw new Error('Video analysis is not enabled. Set OPENAI_VIDEO_MODEL to a video-capable model supported by your API account.');
        response=await ai.responses.create({model:videoModel,tools:[{type:'video_read',execution:'server'}],input:[{role:'user',content:[{type:'input_video_reference',execution:'server',file_id:uploaded.id},{type:'input_text',text:prompt}]}]});
      }finally{try{await ai.files.delete(uploaded.id);}catch(e){console.warn('Temporary video cleanup failed:',e.message);}}
    }else{
      const data='data:'+file.mimetype+';base64,'+file.buffer.toString('base64');
      response=await ai.responses.create({model:process.env.OPENAI_FILE_MODEL||MODEL,input:[{role:'user',content:[{type:'input_text',text:prompt},{type:'input_file',filename:file.originalname,file_data:data,detail:'high'}]}]});
    }
    res.json({answer:response.output_text||'The model returned no text analysis.'});
  }catch(error){
    const status=error.status===403||error.status===429?error.status:500;
    res.status(status).json({error:safeError(error)});
  }
});

app.use((error,_req,res,_next)=>{
  if(error instanceof multer.MulterError)return res.status(413).json({error:'File is too large. Maximum upload size is 25 MB.'});
  res.status(400).json({error:error.message||'Request could not be processed.'});
});

const server=app.listen(PORT,'0.0.0.0',()=>console.log('VIA AI API listening on '+PORT));
server.requestTimeout=300000;
server.headersTimeout=310000;
process.on('SIGTERM',async()=>{server.close();if(pool)await pool.end();process.exit(0);});
