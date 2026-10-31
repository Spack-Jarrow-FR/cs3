const fs=require('fs'),vm=require('vm'),assert=require('assert');
const source=fs.readFileSync(__dirname+'/../src/main/kotlin/com/coflixgold/CoflixBrowserSession.kt','utf8');
const script=source.match(/private val BOOTSTRAP = """([\s\S]*?)"""\.trimIndent\(\)/)[1];
(async()=>{
 const payload=Uint8Array.from({length:1500013},(_,i)=>(i*71+255)&255);
 let request;
 const context={window:{},Uint8Array,btoa,AbortController,fetch:async(url,options)=>{
  request={url,options};return {status:206,headers:{get:k=>({'Content-Type':'video/MP2T','Content-Range':'bytes 10-1500022/1900000','Content-Length':String(payload.length)})[k]||null},arrayBuffer:async()=>payload.buffer};
 }};
 vm.runInNewContext(script,context);
 const transport=context.window.__coflixTransport;
 transport.start('id','https://u14.vidzy.cc/hls2/test/file.ts?gk=opaque','bytes=10-1500022');
 for(let i=0;i<10;i++)await new Promise(resolve=>setImmediate(resolve));
 const meta=transport.meta('id');assert(meta.ready);assert.equal(meta.status,206);assert.equal(meta.type,'video/MP2T');
 assert.equal(request.options.headers.Range,'bytes=10-1500022');
 let encoded='';for(let offset=0;offset<meta.length;offset+=524288)encoded+=transport.chunk('id',offset,524288);
 assert.deepEqual(Buffer.from(encoded,'base64'),Buffer.from(payload));
 transport.drop('id');assert.equal(transport.meta('id'),null);
 context.fetch=async()=>{throw new TypeError('Failed to fetch')};
 transport.start('bad','https://u14.vidzy.cc/hls2/test/file.ts','');
 for(let i=0;i<5;i++)await new Promise(resolve=>setImmediate(resolve));
 assert.equal(transport.meta('bad').error,'TypeError');
 // A stalled audio response must not prevent a separate video response completing.
 const pending=new Map();
 context.fetch=(url,options)=>new Promise((resolve,reject)=>{
  pending.set(url,{resolve,reject,signal:options.signal});
  options.signal.addEventListener('abort',()=>reject(new DOMException('Aborted','AbortError')));
 });
 transport.start('slow','https://u14.vidzy.cc/hls2/slow.ts','');
 transport.start('fast','https://u14.vidzy.cc/hls2/fast.ts','');
 const reply={status:200,headers:{get:()=>null},arrayBuffer:async()=>payload.buffer};
 pending.get('https://u14.vidzy.cc/hls2/fast.ts').resolve(reply);
 for(let i=0;i<5;i++)await new Promise(resolve=>setImmediate(resolve));
 assert(transport.meta('fast').ready);assert(!transport.meta('slow').ready);
 transport.drop('slow');
 assert(pending.get('https://u14.vidzy.cc/hls2/slow.ts').signal.aborted);
 for(let i=0;i<5;i++)await new Promise(resolve=>setImmediate(resolve));
 assert.equal(transport.meta('slow'),null,'Cancelled fetch must not recreate an orphan entry');
 transport.drop('fast');
 // More than the first nine segments, with interleaved tracks and intact bytes.
 context.fetch=async()=>reply;
 for(let n=0;n<32;n++){
  const id='segment-'+n;transport.start(id,'https://u14.vidzy.cc/hls2/'+id+'.ts','');
  for(let i=0;i<3;i++)await new Promise(resolve=>setImmediate(resolve));
  const m=transport.meta(id);assert(m.ready);let chunks='';
  for(let i=0;i<m.length;i+=524288)chunks+=transport.chunk(id,i,524288);
  assert.deepEqual(Buffer.from(chunks,'base64'),Buffer.from(payload));transport.drop(id);
 }
 console.log('OK : 32 segments, téléchargements indépendants, annulation sans fuite ;');
 console.log('OK : transport binaire WebView, réponse partielle 206, Range, transfert par blocs sans altération, nettoyage et erreur réseau.');
})().catch(error=>{console.error(error);process.exitCode=1});
