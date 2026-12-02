import {readFileSync} from 'node:fs';
import vm from 'node:vm';
import test from 'node:test';
import assert from 'node:assert/strict';

const source = readFileSync(new URL('../../../main/assets/action-capture.js', import.meta.url), 'utf8');
function element({action='media.pause', label='Pause', box=[10,10,70,70], style={}, disabled=false, parent=null}={}) {
  return {parentElement:parent, disabled, textContent:'Fallback', clientLeft:0, clientTop:0,
    clientWidth:box[2]-box[0], clientHeight:box[3]-box[1], offsetWidth:box[2]-box[0], offsetHeight:box[3]-box[1],
    style:{display:'block', visibility:'visible', opacity:'1', transform:'none', rotate:'none', scale:'none',
      overflowX:'visible',overflowY:'visible',clipPath:'none',maskImage:'none',contentVisibility:'visible',...style},
    getAttribute(name){return {'data-agent-action':action,'aria-label':label}[name]??null;},
    matches(selector){return selector===':disabled'&&disabled;},closest(){return null;},
    contains(other){return other===this;},getClientRects(){return [this.getBoundingClientRect()];},
    getBoundingClientRect(){return {left:box[0],top:box[1],right:box[2],bottom:box[3],width:box[2]-box[0],height:box[3]-box[1]};}};
}
function collect(elements, viewport=[400,200]) {
  return JSON.parse(JSON.stringify(vm.runInNewContext(source, {
    window:{innerWidth:viewport[0],innerHeight:viewport[1]},
    document:{querySelectorAll(){return elements;}}, getComputedStyle(el){return el.style;},
  })));
}
test('collects measured CSS bounds and accessible names in document order',()=>{
  assert.deepEqual(collect([element()]),{viewportWidth:400,viewportHeight:200,regions:[
    {id:0,action:'media.pause',label:'Pause',left:10,top:10,right:70,bottom:70}]});
  assert.equal(collect([element({label:''})]).regions[0].label,'Fallback');
});
test('disabled and hidden elements do not get native targets',()=>{
  assert.equal(collect([element({disabled:true}),element({style:{display:'none'}}),element({style:{opacity:'0'}})]).regions.length,0);
  const parent=element({style:{visibility:'hidden'}});
  assert.equal(collect([element({parent})]).regions.length,0);
});
test('unknown commands and labels outside bounds reject the entire map',()=>{
  assert.match(collect([element({action:'shell.exec'})]).error,/action/i);
  assert.match(collect([element({label:'x'.repeat(161)})]).error,/label/i);
  const empty=element({label:''}); empty.textContent='';
  assert.match(collect([empty]).error,/label/i);
});
test('overlap clipping and more than eight visible regions fail closed',()=>{
  assert.match(collect([element(),element()]).error,/overlap/i);
  assert.match(collect([element({box:[-1,10,60,70]})]).error,/clip|viewport/i);
  const many=Array.from({length:9},(_,i)=>element({box:[i*70,0,i*70+60,60]}));
  assert.match(collect(many,[1000,200]).error,/eight|8/i);
});
test('rotated skewed reflected and clipped ancestors fail',()=>{
  for(const transform of ['matrix(0, 1, -1, 0, 0, 0)','matrix(1, 0.2, 0, 1, 0, 0)','matrix(-1, 0, 0, 1, 0, 0)']) {
    assert.match(collect([element({parent:element({style:{transform}})})]).error,/transform|rotat|axis/i);
  }
  assert.match(collect([element({parent:element({style:{rotate:'10deg'}})})]).error,/rotat|axis/i);
  assert.match(collect([element({parent:element({style:{clipPath:'circle(50%)'}})})]).error,/clip/i);
  const parent=element({box:[0,0,50,50],style:{overflowX:'hidden',overflowY:'hidden'}});
  assert.match(collect([element({parent})]).error,/clip/i);
});
test('positive axis scaling and translation use final measured geometry',()=>{
  const parent=element({box:[0,0,400,200],style:{transform:'matrix(2, 0, 0, 2, 10, 20)'}});
  const result=collect([element({box:[30,40,130,140],parent})]);
  assert.equal(result.regions[0].left,30);
  assert.equal(result.regions[0].bottom,140);
});
