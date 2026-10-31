const fs=require('fs'),vm=require('vm'),assert=require('assert');
const src=fs.readFileSync(__dirname+'/../src/main/kotlin/com/coflixgold/CoflixWebTest.kt','utf8');
const script=src.match(/private val SCRIPT = """([\s\S]*?)"""\.trimIndent\(\)/)[1];
async function run(kind){
 const reports=[];let tick,read=0;
 const document={querySelector:()=>null,set title(v){reports.push(JSON.parse(v.slice('CoflixTest:'.length)))}};
 let calls=0;const player={currentSrc:()=>kind==='blob'&&calls++===0?'blob:https://vidzy.cc/transient':'https://u14.vidzy.cc/hls2/test/master.m3u8?t=signed'};
 const context={window:{__vzgk:'test-token',videojs:{}},videojs:{getPlayers:()=>({player})},document,location:{href:'https://vidzy.cc/embed-test.html'},URL,
  setInterval:fn=>(tick=fn,1),clearInterval:()=>{},fetch:async url=>{
   assert.equal(new URL(url).searchParams.get('gk'),'test-token');read++;
   if(kind==='error')throw new TypeError('Failed to fetch');
   const body=kind==='valid'&&read>1?'#EXTM3U\n#EXTINF:10,\nseg.ts\n':'#EXTM3U\n#EXT-X-STREAM-INF:BANDWIDTH=1\nindex.m3u8\n';
   return {ok:true,status:200,url,text:async()=>body};
  }};
 vm.runInNewContext(script,context);tick();if(kind==='blob'){assert.equal(read,0);tick();}
 for(let i=0;i<12;i++)await new Promise(resolve=>setImmediate(resolve));
 return reports;
}
(async()=>{
 let r=await run('blob');assert(r.length>0);r=await run('valid');assert(r.some(x=>x.segments===true));
 r=await run('loop');assert(r.some(x=>x.phase==='boucle dans WebView'));
 r=await run('error');assert(r.some(x=>x.error==='TypeError'));
 console.log('OK : JavaScript du test visible, liste valide, boucle, erreur réseau et propagation du jeton.');
})().catch(e=>{console.error(e);process.exitCode=1});
