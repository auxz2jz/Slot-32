const fs=require('fs'),vm=require('vm'),assert=require('assert'),html=fs.readFileSync(__dirname+'/../assets/index.html','utf8');
const c=vm.createContext({Math,Date,console});vm.runInContext(html.match(/<script id="map-engine">([\s\S]*?)<\/script>/)[1]+';this.M=Map3D',c);const M=c.M;
const W=800,H=600, f=1.25,D=6,dist=300,height=15;
const mark=(x,y,z,id,type='flat',a=null)=>({x,y,id,type,age:8,a:a??f*W*D/(2*z),b:a??f*W*D/(2*z),outerEdge:1});
const samples=[200,300,400].map(z=>M.sample(mark(W/2,H/2,z,1),z,D,W,H));
const cal=M.calibrate(samples);assert(Math.abs(cal.f-f)<1e-8);
assert(!M.calibrate([samples[0],samples[0],samples[0]]));
assert(!M.calibrate([samples[0],samples[1],{...samples[2],f:3}]));
const mid=M.estimate(mark(W/2+50,H/2-25,300,1),cal,W,H);assert.equal(mid.z,300);assert.equal(mid.x,15);assert.equal(mid.y,7.5);
const xyz=[[-57,-36,0],[-18,45,0],[72,19,0],[34,-58,0],[-68,22,15],[10,60,15],[52,-20,15],[4,-12,0],[18,24,0],[47,44,0]];
const source=xyz.map(([x,y,h],i)=>mark(W/2+x*f*W/(dist-h),H/2-y*f*W/(dist-h),dist-h,i,h?'top':'flat'));
const map=M.createMap(source,cal,W,H,dist,height,'both');assert.equal(map.points.length,10);
assert(Math.abs(M.distance(map.points[0],map.points[1])-Math.hypot(39,81))<1e-8);
let count=0;for(let i=0;i<72;i++){const angle=i*Math.PI*2/72;
 const obs=map.points.map((p,j)=>{const v=M.project(p,map,W,H,angle);return mark(v.x+Math.sin(i+j)*.6,v.y+Math.cos(i-j)*.6,dist-p.z,9000+i*100+j,p.type)}).filter((m,j)=>(j+i)%4!==0);
 const res=M.locate(map,obs,W,H);assert.equal(res.state,'tracked','at '+i+': '+JSON.stringify(res));assert(res.matched>=7);assert(res.points.filter(p=>p.observed).every(p=>String(p.raw).endsWith(String(Number(p.id.slice(1))-1).padStart(2,'0'))||p.raw%100===Number(p.id.slice(1))-1));count+=res.predicted;
}
assert.equal(M.locate(map,[],W,H).state,'lost');
assert.equal(M.locate(map,source,H,W).state,'lost');
const square=[[-40,-40,0],[-40,40,0],[40,40,0],[40,-40,0]].map(([x,y,z],i)=>mark(W/2+x*f*W/dist,H/2-y*f*W/dist,dist,i));
const symmetric=M.createMap(square,cal,W,H,dist,height,'both');assert.equal(M.locate(symmetric,square,W,H).state,'ambiguous');
console.log('PASS: metric focal estimate, inconsistent sample rejection, XYZ, plane map, 72 angles with occlusion and changing raw IDs, symmetric ambiguity, orientation loss; predicted',count);
// Uneven 36-point constellation like the user setup; end-to-end geometric test at
// angle samples with a contiguous occlusion sector and a non-marker distractor.
const dense=[];
for(let i=0;i<36;i++){const t=i*2.3999632297,r=20+55*Math.sqrt((i+1)/36),x=r*Math.cos(t),y=r*Math.sin(t),z=i<6?15:0;dense.push(mark(W/2+x*f*W/(dist-z),H/2-y*f*W/(dist-z),dist-z,i+1,z?'top':'flat'))}
const denseMap=M.createMap(dense,cal,W,H,dist,15,'both');assert.equal(denseMap.points.length,36);
let recovered=0;for(let k=0;k<24;k++){let yaw=k*Math.PI/12;const observations=denseMap.points.map((p,i)=>{const v=M.project(p,denseMap,W,H,yaw);return mark(v.x+Math.sin(k+i)*.4,v.y+Math.cos(k-i)*.4,dist-p.z,1000+k*100+i,p.type)}).filter(m=>!(m.x>W/2-40&&m.x<W/2+90&&m.y<H/2));
 observations.push(mark(25,25,dist,9999));
 const result=M.locate(denseMap,observations,W,H);assert.equal(result.state,'tracked');for(const v of result.points.filter(p=>p.observed))assert.equal(v.raw%100,Number(v.id.slice(1))-1);recovered+=result.matched;
}
console.log('PASS: 6 dome-top and 30 flat modeled landmarks, 24 angles with occlusion/distractor,',recovered,'correct matches');
