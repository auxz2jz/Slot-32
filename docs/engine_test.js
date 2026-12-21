/* Node-only reproducible synthetic detector and tracker test. */
const assert=require('node:assert/strict'),fs=require('node:fs'),vm=require('node:vm'),path=require('node:path');
const html=fs.readFileSync(path.resolve(__dirname,'../index.html'),'utf8');
const source=html.match(/<script id="engine">([\s\S]*?)<\/script>/)[1];
const E=vm.runInNewContext(source+'\nEngine');
const w=640,h=480,s={bright:150,contrast:45,min:5,max:85,spacing:6};
function sample(shift=0,occlude=false){
 const a=new Uint8ClampedArray(w*h*4);
 for(let i=0;i<a.length;i+=4){a[i]=85;a[i+1]=99;a[i+2]=108;a[i+3]=255}
 function disc(x,y,r,col,flat=1){for(let py=Math.max(0,Math.floor(y-r-1));py<=Math.min(h-1,y+r+1);py++)for(let px=Math.max(0,Math.floor(x-r-1));px<=Math.min(w-1,x+r+1);px++){if(((px-x)/r)**2+((py-y)/(r*flat))**2<=1){const i=4*(py*w+px);a[i]=a[i+1]=a[i+2]=col}}}
 const dot=(x,y,r,flat=1)=>{disc(x,y,r*1.65,15,flat);disc(x,y,r,232,flat)};
 for(const [x,y,r] of [[85,105,8],[195,115,10],[109,200,7],[189,268,9],[70,340,8]])dot(x+shift,y,r);
 for(let i=0;i<6;i++){if(occlude&&i===0)continue;const a=i*Math.PI/3;dot(480-shift+43*Math.cos(a),235+43*Math.sin(a),i%2?8:9,.82+.12*Math.sin(a))}
 return a;
}
let d=E.detect(sample(),w,h,s);
console.log('synthetic detections',d.marks.length,'rejections',d.rej);
assert.equal(d.marks.length,11);
const clusters=E.clusters(d.marks,s.spacing);
assert.equal(clusters.filter(g=>g.complete).length,1);
let tr=new E.Tracker(),prev=tr.update(d.marks),ids=prev.visible.map(t=>t.id).sort((a,b)=>a-b);
for(let shift=2;shift<=12;shift+=2){let result=tr.update(E.detect(sample(shift),w,h,s).marks);assert.equal(result.retention,100);assert.deepEqual(result.visible.map(t=>t.id).sort((a,b)=>a-b),ids)}
const missing=tr.update(E.detect(sample(14,true),w,h,s).marks);assert.equal(missing.visible.length,10);assert.equal(E.clusters(missing.visible,s.spacing).filter(g=>g.complete).length,0);
const recovered=tr.update(E.detect(sample(16),w,h,s).marks);assert.deepEqual(recovered.visible.map(t=>t.id).sort((a,b)=>a-b),ids);
const blank=new Uint8Array(w*h*4);blank.fill(180);assert.equal(E.detect(blank,w,h,s).marks.length,0);
tr.reset();assert.equal(tr.tracks.length,0);assert.equal(tr.next,1);
console.log('PASS: 11 detections, 6-dot group, motion ID continuity, short occlusion recovery, blank rejection, reset');
// Partial dome views must be usable, and a line of flat dots must not be called a dome.
const full=clusters.find(g=>g.complete);
const three=full.dots.filter((_,i)=>i%2===0);
const partial=E.clusters(three,s.spacing);
assert.equal(partial.length,1);assert.equal(partial[0].dots.length,3);assert.equal(partial[0].complete,false);
const collinear=[0,1,2,3].map(i=>({x:100+i*18,y:120,r:8,a:8,b:8}));
assert.equal(E.clusters(collinear,s.spacing).length,0);
// Model a bright circular distractor on a lighter background without a black collar.
const distractor=new Uint8ClampedArray(w*h*4);
for(let i=0;i<distractor.length;i+=4){distractor[i]=distractor[i+1]=distractor[i+2]=145;distractor[i+3]=255}
for(let y=215;y<245;y++)for(let x=300;x<340;x++)if((x-320)**2+(y-230)**2<=100){const i=4*(y*w+x);distractor[i]=distractor[i+1]=distractor[i+2]=205;}
assert.equal(E.detect(distractor,w,h,s).marks.length,0);
console.log('PASS: three-visible-dot partial dome, rejects collinear cluster and bright circle without dark collar');
// White reflective center surrounded by gray ring under direct light: normal threshold
// joins center and collar; high-threshold recovery must isolate the center.
const lit=new Uint8ClampedArray(w*h*4);
for(let i=0;i<lit.length;i+=4){lit[i]=lit[i+1]=lit[i+2]=90;lit[i+3]=255}
for(let y=200;y<=280;y++)for(let x=280;x<=360;x++){
 const r2=(x-320)**2+(y-240)**2,i=4*(y*w+x);
 if(r2<=20**2)lit[i]=lit[i+1]=lit[i+2]=176;
 if(r2<=12**2)lit[i]=lit[i+1]=lit[i+2]=254;
}
const noRescue=E.detect(lit,w,h,{...s,highlights:false});
const rescue=E.detect(lit,w,h,{...s,highlights:true});
assert.equal(noRescue.marks.filter(m=>Math.hypot(m.x-320,m.y-240)<5&&m.r<15).length,0);
assert.equal(rescue.marks.filter(m=>Math.hypot(m.x-320,m.y-240)<5&&m.r<15).length,1);
assert.equal(rescue.highlightRecovered,1);
assert.equal(E.detect(sample(),w,h,{...s,highlights:true}).marks.length,11);
console.log('PASS: high-threshold recovery of gray-collar white center; no duplicate normal dots');

// Rotation/remap tests: a real quarter-turn swaps analysis dimensions. IDs are
// preserved only when the resulting marker geometry distinguishes direction.
const mk=(x,y,r=8)=>({x,y,r,a:r,b:r,angle:0,contrast:90});
const portrait={w:360,h:640},landscape={w:640,h:360};
const distinct=[mk(70,155,7),mk(150,180,9),mk(265,245,8),mk(97,455,11)];
const rotated=distinct.map(m=>({...m,x:portrait.h-1-m.y,y:m.x,angle:Math.PI/2}));
const rt=new E.Tracker();rt.update(distinct);rt.update(distinct);
const orig=rt.tracks.map(t=>t.id);
let remap=rt.reorient(rotated,portrait,landscape);
assert.equal(remap.kind,'rotated');assert.equal(remap.degrees,90);
let oriented=rt.update(rotated);
assert.equal(oriented.retention,100);
for(let i=0;i<rotated.length;i++)assert.equal(oriented.visible.find(t=>Math.hypot(t.x-rotated[i].x,t.y-rotated[i].y)<.01).id,orig[i]);
remap=rt.reorient(distinct,landscape,portrait);assert.equal(remap.kind,'rotated');assert.equal(remap.degrees,-90);
assert.equal(rt.update(distinct).retention,100);
const larger={w:540,h:960},tf=rt.frameTransform(portrait,larger,0);
const scaled=distinct.map(m=>({...m,...tf.point(m),r:m.r*tf.fit,a:m.a*tf.fit,b:m.b*tf.fit}));
assert.equal(rt.reorient(scaled,portrait,larger).kind,'scaled');assert.equal(rt.update(scaled).retention,100);
const locked=new E.Tracker(),near=[mk(123,260,7),mk(191,270,9),mk(237,329,8),mk(156,397,10)];
locked.update(near);locked.update(near);
const tf2=locked.frameTransform(portrait,portrait,Math.PI/2);
const turned=near.map(m=>({...m,...tf2.point(m),angle:Math.PI/2}));
const lockedResult=locked.reorient(turned,portrait,portrait,true);
assert.equal(lockedResult.kind,'rotated');assert.equal(locked.update(turned).retention,100);
const symmetric=new E.Tracker(),sym=[mk(100,200),mk(259,439),mk(259,200),mk(100,439)];
symmetric.update(sym);symmetric.update(sym);
const symNew=sym.map(m=>({...m,x:639-m.y,y:m.x}));
assert.equal(symmetric.reorient(symNew,portrait,landscape).kind,'reacquire');
assert(symmetric.update(symNew).visible.every(t=>t.id>4));
console.log('PASS: portrait→landscape→portrait IDs, scaled analysis dimensions, locked-orientation rotation, ambiguous geometry safely reacquires');
