const fs=require('fs'),vm=require('vm'),assert=require('assert'),path=require('path');
const html=fs.readFileSync(path.resolve(__dirname,'../assets/index.html'),'utf8');
const script=id=>html.match(new RegExp('<script id="'+id+'">([\\s\\S]*?)<\\/script>'))[1];
let time=2000,timers=new Map(),nextTimer=1,requests=[];
const elements=new Map(),ctx={fillRect(){},fillText(){},clearRect(){},drawImage(){}};
function element(id){if(elements.has(id))return elements.get(id);const el={id,value:'',checked:false,hidden:false,disabled:false,textContent:'',width:640,height:480,style:{},classList:{toggle(){}},addEventListener(){},setAttribute(k,v){this[k]=v},querySelector(q){return element(id+q)},getContext(){return ctx},getBoundingClientRect(){return {width:640,height:480,left:0,top:0}}};elements.set(id,el);return el}
const env={console,Date,JSON,Math,Blob,Uint8Array,Uint8ClampedArray,Int32Array,DataView,performance:{now:()=>time},
 document:{getElementById:element,createElement:tag=>element('created-'+tag),addEventListener(){},hidden:false},
 localStorage:{getItem(){return null},setItem(){}},innerWidth:410,innerHeight:820,screen:{orientation:{angle:0,type:'portrait-primary',addEventListener(){}}},
 addEventListener(){},setInterval(){},setTimeout(fn){let id=nextTimer++;timers.set(id,fn);return id},clearTimeout(id){timers.delete(id)},requestAnimationFrame(){return 1},cancelAnimationFrame(){},fetch:()=>new Promise(()=>{}),
 AndroidMarker:{startCamera(){},stopCamera(){},configureCamera(...args){requests.push(args)}}};
env.window=env;const c=vm.createContext(env);
vm.runInContext(script('engine')+'\n'+script('dome-engine')+'\n'+script('exposure-assist')+'\n'+script('app'),c);
const run=code=>vm.runInContext(code,c);
const caps={manual:true,compensation:true,evMin:-6,evMax:6,evStep:1/3,lock:true,isoMin:50,isoMax:1600,shutterMinMs:.05,shutterMaxMs:100,torch:true,torchMax:5,torchDefault:2};
const config={mode:'auto',evSteps:0,locked:false,iso:100,shutterMs:5,torchLevel:2,torch:false};
run('source="camera";runToken=10;starting=true;');
env.nativeCameraEvent('ready',10,{torchSupported:true,cameraCapabilities:caps,cameraConfig:config});
assert.equal(element('exposureMode').disabled,false);
assert.equal(element('torchLevel').disabled,false);
assert.equal(element('manualFields').hidden,true);
env.nativeCameraEvent('cameraTelemetry',10,{id:'initial',first:true,config,iso:200,exposureNs:8500000,aeMode:1,evSteps:0,flashMode:0});
run('changeExposureMode("manual")');assert.equal(requests.length,1);assert.equal(requests[0][2],'manual');assert.equal(requests[0][5],200);assert.equal(requests[0][6],8.5);
const accept=()=>{const a=requests.at(-1),d={mode:a[2],evSteps:a[3],locked:a[4],iso:a[5],shutterMs:a[6],torchLevel:a[7],torch:a[8]};env.nativeCameraEvent('controlApplied',10,{id:a[1],config:d});return d};
let manual=accept();assert.equal(element('manualFields').hidden,false);
env.nativeCameraEvent('cameraTelemetry',10,{id:requests.at(-1)[1],first:true,config:manual,iso:200,exposureNs:8500000,aeMode:0,evSteps:0,flashMode:0});
run('toggleTorch()');assert.equal(requests.at(-1)[2],'manual');assert.equal(requests.at(-1)[8],true);
let on=accept();env.nativeCameraEvent('cameraTelemetry',10,{id:requests.at(-1)[1],first:true,config:on,iso:200,exposureNs:8500000,aeMode:0,evSteps:0,flashMode:2,flashState:3});
run('toggleTorch()');let off=accept();env.nativeCameraEvent('cameraTelemetry',10,{id:requests.at(-1)[1],first:true,config:off,iso:200,exposureNs:8500000,aeMode:0,evSteps:0,flashMode:0,flashState:2});
assert(run('nativeTorchChecks.has(true)&&nativeTorchChecks.has(false)'));
assert(run('testedModes.has("manual")'));
run('changeExposureMode("marker")');let assist=accept();assert.equal(assist.mode,'marker');assert(element('ev').disabled);
env.nativeCameraEvent('cameraTelemetry',10,{id:requests.at(-1)[1],first:true,config:assist,iso:200,exposureNs:8500000,aeMode:1,aeState:2,evSteps:0,flashMode:0});
time+=2000;run('sampleExposure(new Uint8Array(4*4*4).fill(255),4,4,[{centerBrightness:250}],performance.now())');assert.equal(requests.at(-1)[3],-1);accept();
run('cameraCaps={...cameraCaps,manual:false,compensation:false,lock:false,torchMax:1};cameraDesired={...cameraDesired,mode:"auto"};syncCameraUI()');
assert(element('exposureMode[value=manual]').disabled&&element('exposureMode[value=marker]').disabled);
assert(element('ev').disabled&&element('torchLevel').disabled&&element('aeLock').disabled);
console.log('PASS: mocked native ready, manual seed, flashlight preserves manual, capture evidence, marker assist EV and capability gating');
