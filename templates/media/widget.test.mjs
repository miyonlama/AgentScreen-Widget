import assert from 'node:assert/strict';
import test from 'node:test';
import vm from 'node:vm';
import {readFileSync} from 'node:fs';

const root = new URL('./', import.meta.url);
function render(data = {}, compact = false, width = compact ? 164 : 344) {
  const html = readFileSync(new URL('widget.html', root), 'utf8');
  const script = [...html.matchAll(/<script[^>]*>([\s\S]*?)<\/script>/gi)].at(-1)[1];
  const elements = Object.fromEntries(['widget','art','artwork','placeholder','source','title','artist','controls','previous','toggle','next','setup','hint','play-icon','pause-icon'].map(id => {
    const element = {textContent:'', hidden:false, disabled:false, dataset:{}, attributes:{},
      setAttribute(name,value){this.attributes[name]=value;if(name==='hidden')this.hidden=true;}, removeAttribute(name){delete this.attributes[name];if(name==='hidden')this.hidden=false;}};
    Object.defineProperty(element, 'innerHTML', {set(){throw Error('Metadata must remain text');}});
    return [id, element];
  }));
  const listeners={};
  vm.runInNewContext(script, {window:{agentData:data,matchMedia:q=>({matches:[...q.matchAll(/\(max-(width|height):(\d+)px\)/g)].some(([,axis,max])=>(axis==='width'?width:178)<=Number(max))}),addEventListener:(event,callback)=>{listeners[event]=callback;}},
    document:{getElementById:id=>elements[id]}}, {timeout:1000});
  elements.resizeTo=small=>{width=small?164:344;listeners.resize?.();};
  return elements;
}

test('all authored values are strings and source and shipped assets match', () => {
  const data=JSON.parse(readFileSync(new URL('data.json',root),'utf8'));
  assert.equal(data['agent.media.enabled'],'true');
  assert.ok(Object.values(data).every(value=>typeof value==='string'));
  for(const path of ['widget.html','data.json','assets/display.ttf','assets/OFL.txt']) {
    assert.deepEqual(readFileSync(new URL(path,root)),readFileSync(new URL('../../app/src/main/assets/templates/media/'+path,root)));
  }
});

test('metadata is text and missing metadata has honest fallbacks', () => {
  const hostile=render({'media.status':'playing','media.title':'<img src=x>','media.artist':'<script>x</script>'});
  assert.equal(hostile.title.textContent,'<img src=x>');
  assert.equal(hostile.artist.textContent,'<script>x</script>');
  const missing=render({'media.status':'playing'});
  assert.equal(missing.title.textContent,'Unknown track');
  assert.equal(missing.artist.textContent,'Unknown artist');
});

test('all six source states render appropriate copy', () => {
  for(const [state,title] of [['playing','Unknown track'],['paused','Unknown track'],
      ['permission_required','Connect your music'],['connecting','Reconnecting to media'],
      ['empty','Nothing playing yet'],['unavailable','Media access unavailable']]) {
    assert.equal(render({'media.status':state}).title.textContent,title,state);
  }
});

test('only supported transport actions receive enabled controls', () => {
  const playing=render({'media.status':'playing','media.canPause':'true','media.canNext':'true'});
  assert.equal(playing.toggle.attributes['data-agent-action'],'media.pause');
  assert.equal(playing.toggle.disabled,false);
  assert.equal(playing.previous.disabled,true);
  assert.equal(playing.next.disabled,false);
  const paused=render({'media.status':'paused','media.canPlay':'true'});
  assert.equal(paused.toggle.attributes['data-agent-action'],'media.play');
  assert.equal(paused.toggle.disabled,false);
  assert.equal(render({'media.status':'empty'}).toggle.disabled,true);
});

test('artwork accepts the exact managed image route only', () => {
  const good='https://agentwidget.local/runtime/media/'+'a'.repeat(64)+'.png';
  assert.equal(render({'media.artwork':good}).artwork.attributes.src,good);
  for(const bad of ['https://example.com/art.png','content://media/1','file:///secret',good+'?x',good.replace('.png','/../x.png')]) {
    const result=render({'media.artwork':bad});
    assert.equal(result.artwork.hidden,true,bad);
    assert.equal(result.placeholder.hidden,false,bad);
    assert.equal(result.artwork.attributes.src,undefined,bad);
  }
});

test('compact mode keeps artwork or setup action and asks for resize', () => {
  const compact=render({'media.status':'paused','media.canOpen':'true'},true);
  assert.equal(compact.art.disabled,false);
  assert.equal(compact.art.attributes['data-agent-action'],'media.open');
  assert.equal(compact.hint.hidden,false);
  assert.equal(compact.toggle.disabled,true);
  const setup=render({'media.status':'permission_required'},true);
  assert.equal(setup.art.attributes['data-agent-action'],'media.setup');
  assert.equal(setup.art.disabled,false);
  assert.equal(setup.setup.hidden,true);
});

test('setup has one visible control row instead of overlapping transport', () => {
  const setup=render({'media.status':'permission_required'});
  assert.equal(setup.controls.hidden,true);
  assert.equal(setup.setup.hidden,false);
  assert.equal(render({'media.status':'playing'}).controls.hidden,false);
});

test('SVG visibility uses reflected attributes on older WebViews', () => {
  const playing=render({'media.status':'playing','media.artwork':'https://agentwidget.local/runtime/media/'+'a'.repeat(64)+'.png'});
  assert.equal(playing.placeholder.attributes.hidden,'');
  assert.equal(playing['play-icon'].attributes.hidden,'');
  assert.equal(playing['pause-icon'].attributes.hidden,undefined);
});

test('final WebView resize re-evaluates compact actions', () => {
  const result=render({'media.status':'playing','media.canPause':'true'},true);
  assert.equal(result.toggle.disabled,true);
  result.resizeTo(false);
  assert.equal(result.toggle.disabled,false);
  assert.equal(result.controls.hidden,false);
  assert.equal(result.hint.hidden,true);
});

test('too-narrow artwork never advertises an undersized native target', () => {
  const result=render({'media.status':'paused','media.canOpen':'true'},true,120);
  assert.equal(result.art.disabled,true);
});
