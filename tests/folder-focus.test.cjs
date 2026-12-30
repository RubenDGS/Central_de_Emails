const {test}=require('node:test');
const assert=require('node:assert/strict');
const fs=require('node:fs');
const vm=require('node:vm');
const source=fs.readFileSync(__dirname+'/../app/src/main/assets/sapo-monitor/folder-focus.js','utf8');
function harness(title='Selecionar pasta', readOnly=false) {
  const listeners={};let sync;
  const body={};
  const dialog={textContent:title, parentElement:body, hidden:false, style:{},
    getAttribute:()=>null,getClientRects:()=>dialog.hidden?[]:[{}]};
  const input={parentElement:dialog,readOnly,isConnected:true,matches:()=>true,
    blur:()=>{document.activeElement=null;}};
  const document={body,documentElement:{},activeElement:null,querySelectorAll:()=>[input],
    addEventListener:(name,fn)=>{listeners[name]=fn;}};
  vm.runInNewContext(source,{document,MutationObserver:class {constructor(fn){sync=fn;}observe(){}},Map});
  return {input,dialog,document,sync,focus:()=>{document.activeElement=input;listeners.focusin({target:input});},
    tap:()=>listeners.pointerdown({target:input}),tab:()=>listeners.keydown({target:body,key:'Tab'})};
}
test('folder picker suppresses autofocus and leaves the folder list available',()=>{
  const h=harness();h.focus();assert.equal(h.input.readOnly,true);assert.equal(h.document.activeElement,null);
});
test('tapping search enables typing and keeps focus through later DOM updates',()=>{
  const h=harness();h.tap();h.focus();h.sync();
  assert.equal(h.input.readOnly,false);assert.equal(h.document.activeElement,h.input);
});
test('compose and other search fields are not changed',()=>{
  const h=harness('Contactos e grupos');h.focus();
  assert.equal(h.input.readOnly,false);assert.equal(h.document.activeElement,h.input);
});
test('closing and reopening the picker requires another explicit search tap',()=>{
  const h=harness();h.tap();h.dialog.hidden=true;h.sync();
  assert.equal(h.input.readOnly,false);h.dialog.hidden=false;h.sync();h.focus();
  assert.equal(h.input.readOnly,true);assert.equal(h.document.activeElement,null);
});
test('the original readonly state is preserved',()=>{
  const h=harness('Selecionar pasta',true);h.tap();assert.equal(h.input.readOnly,true);
  h.input.isConnected=false;h.sync();assert.equal(h.input.readOnly,true);
});
test('autofocus fired immediately on insertion is suppressed before observer delivery',()=>{
  const h=harness('Carregar');h.dialog.textContent='Selecionar pasta';h.focus();
  assert.equal(h.input.readOnly,true);assert.equal(h.document.activeElement,null);
});

test('minified modal markup without text separators still identifies the picker',()=>{
  const h=harness('Selecionar pastaCaixa de EntradaEnviados');h.focus();
  assert.equal(h.input.readOnly,true);assert.equal(h.document.activeElement,null);
});

test('explicit keyboard navigation into search is supported without enabling autofocus',()=>{
  const h=harness();h.tab();h.focus();assert.equal(h.input.readOnly,false);
  assert.equal(h.document.activeElement,h.input);
});
