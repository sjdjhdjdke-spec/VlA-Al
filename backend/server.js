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

const app=express(); app.use(helmet()); app.use(cors({origin:process.env.CORS_ORIGIN?.split(',')||false})); app.use(express.json({limit:'8mb'}));
const upload=multer({storage:multer.memoryStorage(),limits:{fileSize:25*1024*1024,files:1},fileFilter:(_req,file,cb)=>{
  const allowed=new Set(['image/jpeg','image/png','image/webp','video/mp4','application/pdf','text/plain','text/markdown','text/csv','application/vnd.openxmlformats-officedocument.wordprocessingml.document','application/vnd.openxmlformats-officedocument.presentationml.presentation','application/vnd.openxmlformats-officedocument.spreadsheetml.sheet']);
  cb(allowed.has(file.mimetype)?null:new Error('Unsupported file type. Use JPG, PNG, WEBP, MP4, PDF, TXT, CSV, DOCX, PPTX or XLSX.'),allowed.has(file.mimetype));
}});
const pool=process.env.DATABASE_URL?new pg.Pool({connectionString:process.env.DATABASE_URL,ssl:process.env.PGSSL==='true'?{rejectUnauthorized:false}:undefined}):null;
const ai=process.env.OPENAI_API_KEY?new OpenAI({apiKey:process.env.OPENAI_API_KEY}):null;
const secret=process.env.JWT_SECRET;
if(!secret) console.warn('JWT_SECRET is missing; auth routes will be unavailable.');
const auth=(req,res,next)=>{try{const raw=(req.headers.authorization||'').replace(/^Bearer /,'');req.user=jwt.verify(raw,secret);next();}catch{return res.status(401).json({error:'Sign in required'});}};
const admin=(req,res,next)=>req.user?.role==='admin'?next():res.status(403).json({error:'Admin access required'});
const db=async(sql,args=[])=>{if(!pool)throw new Error('DATABASE_URL is not configured');return pool.query(sql,args);};
if(pool && process.env.ADMIN_EMAIL && process.env.ADMIN_PASSWORD){
  const hash=await bcrypt.hash(process.env.ADMIN_PASSWORD,12);
  await pool.query("INSERT INTO users(email,password_hash,role) VALUES($1,$2,'admin') ON CONFLICT(email) DO NOTHING",[process.env.ADMIN_EMAIL.toLowerCase(),hash]);
}
app.use(express.static(new URL('./public', import.meta.url).pathname));
app.get('/admin',(_req,res)=>res.sendFile(new URL('./public/admin.html',import.meta.url).pathname));
app.get('/health',(_req,res)=>res.json({ok:true,service:'VIA AI API'}));
app.post('/api/auth/register',rateLimit({windowMs:900000,limit:10}),async(req,res)=>{try{const email=String(req.body.email||'').trim().toLowerCase(),password=String(req.body.password||'');if(!/^\S+@\S+\.\S+$/.test(email)||password.length<10)return res.status(400).json({error:'Valid email and password (10+ characters) required'});const hash=await bcrypt.hash(password,12);const role='user';const q=await db('INSERT INTO users(email,password_hash,role) VALUES($1,$2,$3) RETURNING id,email,role,plan,active',[email,hash,role]);const u=q.rows[0];res.status(201).json({token:jwt.sign({id:u.id,email:u.email,role:u.role},secret,{expiresIn:'7d'}),user:u});}catch(e){res.status(400).json({error:e.code==='23505'?'Account already exists':e.message});}});
app.post('/api/auth/login',rateLimit({windowMs:900000,limit:20}),async(req,res)=>{try{const q=await db('SELECT * FROM users WHERE email=$1',[String(req.body.email||'').toLowerCase()]);const u=q.rows[0];if(!u||!u.active||!await bcrypt.compare(String(req.body.password||''),u.password_hash))return res.status(401).json({error:'Invalid credentials or inactive account'});res.json({token:jwt.sign({id:u.id,email:u.email,role:u.role},secret,{expiresIn:'7d'}),user:{id:u.id,email:u.email,role:u.role,plan:u.plan,active:u.active}});}catch(e){res.status(503).json({error:e.message});}});
app.post('/api/chat',rateLimit({windowMs:60000,limit:30}),async(req,res)=>{try{if(!ai)return res.status(503).json({error:'AI provider is not configured'});const message=String(req.body.message||'').trim();if(!message||message.length>12000)return res.status(400).json({error:'Message must be 1–12000 characters'});let user=null;const raw=(req.headers.authorization||'').replace(/^Bearer /,'');if(raw){try{user=jwt.verify(raw,secret);}catch{}}if(user){const q=await db('SELECT active,plan FROM users WHERE id=$1',[user.id]);if(!q.rows[0]?.active)return res.status(403).json({error:'Account disabled'});const limit=q.rows[0].plan==='premium'?1000:q.rows[0].plan==='pro'?300:30;const count=await db("SELECT COUNT(*)::int AS n FROM usage_events WHERE user_id=$1 AND created_at>NOW()-INTERVAL '1 day'",[user.id]);if(count.rows[0].n>=limit)return res.status(429).json({error:'Daily plan limit reached'});await db('INSERT INTO usage_events(user_id) VALUES($1)',[user.id]);}const r=await ai.responses.create({model:process.env.OPENAI_MODEL||'gpt-4.1-mini',input:message});res.json({answer:r.output_text||'No response text returned.'});}catch(e){res.status(500).json({error:'Request failed',details:process.env.NODE_ENV==='development'?e.message:undefined});}});
app.post('/api/analyze',rateLimit({windowMs:60000,limit:8}),upload.single('file'),async(req,res)=>{
  if(!ai)return res.status(503).json({error:'AI provider is not configured'});
  const file=req.file;if(!file)return res.status(400).json({error:'Choose a file to analyze.'});
  const prompt=String(req.body.prompt||'Please analyze this attachment and explain the important details.').slice(0,8000);
  try{
    let response;
    if(file.mimetype.startsWith('image/')){
      const data='data:'+file.mimetype+';base64,'+file.buffer.toString('base64');
      response=await ai.responses.create({model:process.env.OPENAI_VISION_MODEL||process.env.OPENAI_MODEL||'gpt-4.1-mini',input:[{role:'user',content:[{type:'input_text',text:prompt},{type:'input_image',image_url:data,detail:'high'}]}]});
    }else if(file.mimetype==='video/mp4'){
      const uploaded=await ai.files.create({file:await toFile(file.buffer,file.originalname,{type:file.mimetype}),purpose:'user_data'});
      try{
        response=await ai.responses.create({model:process.env.OPENAI_VIDEO_MODEL||'gpt-6.3-astra',tools:[{type:'video_read',execution:'server'}],input:[{role:'user',content:[{type:'input_video_reference',execution:'server',file_id:uploaded.id},{type:'input_text',text:prompt}]}]});
      }finally{try{await ai.files.delete(uploaded.id);}catch(err){console.warn('Could not delete temporary video file:',err.message);}}
    }else{
      const data='data:'+file.mimetype+';base64,'+file.buffer.toString('base64');
      response=await ai.responses.create({model:process.env.OPENAI_FILE_MODEL||process.env.OPENAI_MODEL||'gpt-4.1-mini',input:[{role:'user',content:[{type:'input_text',text:prompt},{type:'input_file',filename:file.originalname,file_data:data,detail:'high'}]}]});
    }
    res.json({answer:response.output_text||'The model did not return a text analysis.'});
  }catch(e){console.error('Attachment analysis failed:',e.message);res.status(502).json({error:'Attachment analysis failed. Check that your API key and selected model support this file type.',details:process.env.NODE_ENV==='development'?e.message:undefined});}
});
app.get('/api/admin/overview',auth,admin,async(_req,res)=>{try{const q=await db("SELECT COUNT(*)::int AS users,COUNT(*) FILTER(WHERE active)::int AS active_users,COUNT(*) FILTER(WHERE role='admin')::int AS admins FROM users");const u=await db("SELECT COUNT(*)::int AS requests_today FROM usage_events WHERE created_at>NOW()-INTERVAL '1 day'");res.json({...q.rows[0],...u.rows[0]});}catch(e){res.status(503).json({error:e.message});}});
app.get('/api/admin/users',auth,admin,async(_req,res)=>{try{const q=await db('SELECT id,email,role,plan,active,created_at FROM users ORDER BY created_at DESC LIMIT 500');res.json({users:q.rows});}catch(e){res.status(503).json({error:e.message});}});
app.patch('/api/admin/users/:id',auth,admin,async(req,res)=>{try{const {active,plan}=req.body;if(typeof active!=='boolean'&&!['free','pro','premium'].includes(plan))return res.status(400).json({error:'Provide active boolean or valid plan'});const q=await db('UPDATE users SET active=COALESCE($1,active),plan=COALESCE($2,plan) WHERE id=$3 RETURNING id,email,role,plan,active',[typeof active==='boolean'?active:null,['free','pro','premium'].includes(plan)?plan:null,req.params.id]);if(!q.rowCount)return res.status(404).json({error:'User not found'});res.json(q.rows[0]);}catch(e){res.status(400).json({error:e.message});}});
app.use((err,_req,res,_next)=>{if(err instanceof multer.MulterError)return res.status(413).json({error:'File is too large. Maximum upload size is 25 MB.'});res.status(400).json({error:err.message||'Upload failed.'});});
const port=process.env.PORT||8080;app.listen(port,()=>console.log('VIA AI API listening on '+port));
