const fs=require('fs'),vm=require('vm'),assert=require('assert'),path=require('path');
const html=fs.readFileSync(path.resolve(__dirname,'../assets/index.html'),'utf8');
const script=id=>html.match(new RegExp('<script id="'+id+'">([\\s\\S]*?)<\\/script>'))[1];
const c=vm.createContext({});vm.runInContext(script('engine')+'\n'+script('dome-engine')+'\nglobalThis.D=DomeEngine',c);
const D=c.D, settings={mode:'both',spacing:6,domeModel:true,sideRadius:13.5,sideDrop:7};
let nextRaw=1000;
function sceneDome(offset,phase,raw,opts={}){
 const scale=opts.scale||3,c=.74,si=Math.sqrt(1-c*c),a=scale*3,top={x:offset.x,y:offset.y,a,b:a*c,angle:0,r:a*Math.sqrt(c),id:raw.top,outerEdge:.1,physical:'top'};
 if(opts.topOnly)return [top];
 const out=[top],present=new Set();
 for(let i=0;i<5;i++){
  const p=phase+i*D.PERIOD;if(Math.sin(p)<-.32||opts.hidden?.includes(i))continue;
  present.add(i);if(!raw.side.has(i))raw.side.set(i,++nextRaw);
  const b=a*(.44+.34*Math.max(0,Math.sin(p)));
  out.push({x:top.x+scale*13.5*Math.cos(p),y:top.y+scale*(13.5*Math.sin(p)*c-7*si),a,b,angle:p,r:Math.sqrt(a*b),id:raw.side.get(i),physical:i,outerEdge:.05});
 }
 for(const i of raw.side.keys())if(!present.has(i))raw.side.delete(i);return out;
}
const t=new D.Tracker(),raw={top:100,side:new Map()},physical=new Map(),returns=[];
let groupsSeen=0,topLabel=null,sideObservations=0,mismatch=0,epochs=new Set();
for(let f=0;f<280;f++){
 const ms=sceneDome({x:180,y:160},f*.047,raw);
 const r=t.update(ms,settings,f*40);
 const tmark=r.labels.get(raw.top);if(tmark?.type==='top'){if(!topLabel)topLabel=tmark.text;assert.equal(tmark.text,topLabel)}
 const g=r.groups.find(x=>x.dots.some(d=>d.id===raw.top));if(g?.kind==='model'){groupsSeen++;epochs.add(g.pose.epoch);
 for(const m of ms.filter(x=>x.physical!=='top')){const l=r.labels.get(m.id);if(l?.type!=='side')continue;sideObservations++;if(physical.has(m.physical)){if(physical.get(m.physical)!==l.text)mismatch++}else physical.set(m.physical,l.text)}
 }
}
console.log('rotation', {groupsSeen,topLabel,physical:[...physical],sideObservations,mismatch,epochs:[...epochs],stats:t.stats});
assert(groupsSeen>=260,'model fit across rotation');assert.equal(physical.size,5,'all five slots entered view');assert.equal(mismatch,0,'side slot changes despite continuous phase');assert.equal(epochs.size,1,'unexpected phase reset');assert(t.stats.sideReturns>=5);
const rr=t.update(sceneDome({x:182,y:160},13.2,raw,{topOnly:true}),settings,11300);
assert(rr.groups.some(g=>g.kind==='anchor'&&g.domeId===1));assert.equal(rr.labels.get(raw.top).text,'D1-T');
// Blind interval: returning side IDs are intentionally rebased, not falsely stable.
const blind=t.update(sceneDome({x:183,y:161},15.5,raw),settings,12500);
console.log('blind',blind.groups.map(g=>({id:g.domeId,kind:g.kind,pose:g.pose})));
const b=blind.groups.find(g=>g.domeId===1&&g.kind==='model');assert(b&&b.pose.epoch>1);assert(b.pose.reset);assert(blind.stats.phaseResets>=1);
// Six separate domes and 30 planar stickers (non-overlapping positions).
const multi=new D.Tracker(), raws=Array.from({length:6},(_,i)=>({top:200+i,side:new Map()}));
let flat=[];for(let i=0;i<30;i++)flat.push({id:300+i,x:30+(i%10)*32,y:400+Math.floor(i/10)*32,a:5,b:4.8,r:4.9,angle:.08,outerEdge:1});
let mm=[];
for(let f=0;f<32;f++){mm=[...flat,...raws.flatMap((r,i)=>sceneDome({x:70+(i%3)*155+f*.3,y:80+Math.floor(i/3)*155},f*.04+i*.1,r))];const o=multi.update(mm,settings,40*f);if(f===31){console.log('mixed', {groups:o.groups.length,models:o.groups.filter(g=>g.kind==='model').length,flatLike:o.flatLike,unclassified:o.unclassified,ids:o.groups.map(g=>g.domeId)});assert.equal(o.groups.filter(g=>g.kind==='model').length,6);assert.equal(o.flatLike,30);assert.equal(new Set(o.groups.map(g=>g.domeId)).size,6)}}
const planar=new D.Tracker().update(flat,settings,0);assert.equal(planar.groups.length,0);assert.equal(planar.flatLike,30);
const noModel=new D.Tracker().update(mm,{...settings,domeModel:false},0);assert(noModel.groups.every(g=>!g.pose));
console.log('PASS: continuous turn, five returning side slots, anchor-only, blind epoch rebase, six domes plus flat markers, planar rejection');
