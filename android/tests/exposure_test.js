const fs=require('fs'),vm=require('vm'),assert=require('assert');
const html=fs.readFileSync(require('path').resolve(__dirname,'../assets/index.html'),'utf8');
const script=id=>html.match(new RegExp('<script id="'+id+'">([\\s\\S]*?)<\\/script>'))[1];
const context=vm.createContext({});
vm.runInContext(script('exposure-assist')+';globalThis.E=ExposureAssist;',context);
const e=context.E,caps={compensation:true,evMin:-12,evMax:12,evStep:1/3};
assert(Math.abs(e.fromLog(e.toLog(750,50,3200),50,3200)-750)<1e-6);
assert.equal(e.decision(0,caps,{markerSamples:2,markerMean:251,nearWhiteCentersPct:100,regionNearWhitePct:2},false).next,-1);
assert.equal(e.decision(0,caps,{markerSamples:2,markerMean:170,nearWhiteCentersPct:0,regionNearWhitePct:0},false).next,1);
assert.equal(e.decision(0,caps,{markerSamples:2,markerMean:215,nearWhiteCentersPct:0,regionNearWhitePct:0},false).next,0);
assert.equal(e.decision(0,caps,{markerSamples:0,regionNearWhitePct:10},false).next,0);
assert.equal(e.decision(0,caps,{markerSamples:0,regionNearWhitePct:10},true).next,-1);
assert.equal(e.decision(-7,caps,{markerSamples:2,markerMean:250,nearWhiteCentersPct:100},true).next,-7);
assert.equal(e.decision(0,{...caps,compensation:false},{markerSamples:2,markerMean:251},true).next,0);
let rgba=new Uint8Array(8*8*4);for(let j=0;j<rgba.length;j+=4){rgba[j]=rgba[j+1]=rgba[j+2]=255;rgba[j+3]=255}
let stats=e.metrics(rgba,8,8,[{centerBrightness:250},{centerBrightness:200}]);
assert.equal(stats.regionNearWhitePct,100);assert.equal(stats.nearWhiteCentersPct,50);assert.equal(stats.markerMean,225);
console.log('PASS: log sliders, clipping sample, marker assist hysteresis, bounds, unsupported/no-focus guards');
