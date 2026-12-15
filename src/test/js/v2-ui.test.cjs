const {test}=require('node:test');
const assert=require('node:assert/strict');
const fs=require('node:fs');
const path=require('node:path');
const vm=require('node:vm');
const assets=path.join(__dirname,'../../main/resources/static/assets');
class Element {
  constructor(tag,value='') {
    this.tag=tag;this.textContent=value??'';this.children=[];this.attributes={};this.listeners={};this.value='';
    this.classList={add:()=>{},remove:()=>{},toggle:()=>{}};this.style={};this.disabled=false;
  }
  append(...nodes) { for(const n of nodes){if(n instanceof Element)n.parentElement=this;this.children.push(n);} }
  prepend(...nodes){for(const n of nodes)if(n instanceof Element)n.parentElement=this;this.children.unshift(...nodes);}
  replaceChildren(...nodes){this.children=[];this.append(...nodes);}
  setAttribute(k,v){this.attributes[k]=v;}
  getAttribute(k){return this.attributes[k];}
  removeAttribute(k){delete this.attributes[k];}
  addEventListener(name,fn){(this.listeners[name]??=[]).push(fn);}
  async dispatchEvent(event){for(const fn of this.listeners[event.type]??[])await fn(event);}
  closest(tag){let n=this;while(n && n.tag!==tag)n=n.parentElement;return n;}
  querySelector(selector){return walk(this).find(n=>selector==='.v2-lookup select:disabled' && n.tag==='select'&&n.disabled);}
  createTHead(){const n=new Element('thead');this.append(n);return n;}
  createTBody(){const n=new Element('tbody');this.append(n);return n;}
  insertRow(){const n=new Element('tr');this.append(n);return n;}
  insertCell(){const n=new Element('td');this.append(n);return n;}
  scrollIntoView(){}
  reset(){}
  after(){}
  get elements(){return {namedItem:name=>walk(this).find(n=>n.name===name)};}
  get firstChild(){return this.children[0];}
}
function walk(node){return node instanceof Element ? [node,...node.children.flatMap(walk)] : [];}
function content(node){return node instanceof Element ? [node.textContent,...node.children.map(content)].join(' ') : String(node??'');}
const settle=()=>new Promise(resolve=>setImmediate(resolve));
function deferred(){let resolve,reject;const promise=new Promise((a,b)=>{resolve=a;reject=b;});return {promise,resolve,reject};}
function context(page='service-admin',api=async()=>[]) {
  const host=new Element('main'),actions=[],errors=[];
  const c={page,Node:Element,Date,Intl,URLSearchParams,Map,Number,String,Object,Math,Promise,setTimeout,clearTimeout,queueMicrotask,
    Event:class{constructor(type){this.type=type;}},window:{addEventListener:()=>{}},
    document:{createElement:tag=>new Element(tag),body:new Element('body')},
    text:(tag,value)=>new Element(tag,value),navigation:async()=>({id:1,roles:['ADMIN'],permissions:[]}),
    find:(selector,root=host)=> selector.startsWith('#') ? host : walk(root).find(n=>n.name===selector.match(/name=([^\]]+)/)?.[1]),
    api,message:value=>errors.push(value),date:value=>value??'—',status:value=>new Element('span',value),
    loadingText:()=>new Element('p','正在加载…'),
    action:(label,work)=>{const e=new Element('button',label);e.work=work;actions.push(e);return e;},
    submit:(form,work)=>{form.submitWork=work;},
    param:values=>new URLSearchParams(Object.entries(values).filter(([,v])=>v!==''&&v!=null)).toString(),
    field:(spec,defaults={})=>{const label=new Element('label',spec.label),input=new Element(spec.options?'select':'input');input.name=spec.name;input.value=defaults[spec.name]??spec.options?.[0]?.[0]??'';label.append(input);return label;},
    FormData:class{constructor(form){this.form=form;}*[Symbol.iterator](){for(const n of walk(this.form))if(n.name&&!n.disabled)yield [n.name,n.value];}},
    table:(host,headers,rows)=>{host.replaceChildren();for(const row of rows){const tr=new Element('tr');tr.append(...row);host.append(tr);}},
    link:(label,url)=>Object.assign(new Element('a',label),{href:url})
  };
  c.buttons=(...items)=>{const n=new Element('div');n.append(...items);return n;};
  vm.createContext(c);vm.runInContext(fs.readFileSync(path.join(assets,'v2-ui.js'),'utf8'),c);
  return {c,host,actions,errors,run:file=>vm.runInContext(fs.readFileSync(path.join(assets,file),'utf8'),c)};
}
const task=(id,extra={})=>({id,title:'任务 '+id,role_name:'照护',starts_at:'2030-01-02T09:00:00',ends_at:'2030-01-02T10:00:00',
  server_time:'2030-01-01T12:00:00',status:'PUBLISHED',remaining:2,capacity:2,location:'站内',content:'清洁',...extra});

test('later task selection survives an older response (execute actual service page)',async()=>{
  const a=deferred(),b=deferred();
  const view=context('service-admin',url=>url.includes('/1/bookings')?a.promise:url.includes('/2/bookings')?b.promise:Promise.resolve([task(1),task(2)]));
  view.run('service.js');await settle();
  const buttons=view.actions.filter(n=>n.textContent==='报名与工时');
  assert.equal(buttons.length,2);
  const first=buttons[0].work(),second=buttons[1].work();
  b.resolve({items:[]});await second;assert.match(content(view.host),/任务 2 · #2/);
  a.resolve({items:[]});await first;
  assert.match(content(view.host),/任务 2 · #2/);assert.doesNotMatch(content(view.host),/任务 1 · #1/);
  assert.deepEqual(view.errors,[]);
});
test('outdated failure cannot erase current successful content',async()=>{
  const {c,host}=context(),load=c.v2Loader(host),a=deferred(),b=deferred();
  const first=load(()=>a.promise,v=>host.replaceChildren(v));
  const second=load(()=>b.promise,v=>host.replaceChildren(v));
  b.resolve('最新记录');await second;a.reject(new Error('旧请求失败'));await first;
  assert.equal(content(host).trim(),'最新记录');assert.equal(host.getAttribute('aria-busy'),undefined);
});
test('full, ended, booked tasks disable booking on the actual volunteer page',async()=>{
  const view=context('service',async url=>url.includes('/history')?{items:[],totals:{minutes:0,completed:0}}:[
    task(1,{remaining:0}),task(2,{server_time:'2030-01-03T00:00:00'}),task(3,{own_status:'BOOKED'}),task(4)]);
  view.run('service.js');await settle();
  for(const label of ['名额已满','已结束','已报名'])assert.equal(view.actions.find(n=>n.textContent===label)?.disabled,true,label);
  assert.equal(view.actions.find(n=>n.textContent==='报名')?.disabled,false);
});
test('attendance windows use Beijing server time and retain the 30-minute checkout grace',()=>{
  const {c}=context();
  const row={...task(1),status:'BOOKED',task_status:'PUBLISHED',minutes:null};
  assert.equal(c.v2Attendance(row).cancel,true);
  assert.equal(c.v2Attendance({...row,server_time:'2030-01-02T09:00:00'}).checkIn,true);
  assert.equal(c.v2Attendance({...row,checked_in_at:'2030-01-02T09:00:00',server_time:'2030-01-02T10:30:00'}).checkOut,true);
  assert.equal(c.v2Attendance({...row,server_time:'2030-01-02T10:30:00.001'}).correct,true);
  assert.equal(c.v2Attendance({...row,status:'CANCELLED',server_time:'2030-01-02T09:00:00'}).checkIn,false);
});
test('quantities preserve empty vs zero and exact thousandths',()=>{
  const {c}=context();
  for(const bad of ['', ' ', '-1','1.2345','1e8','1000000000','abc'])assert.equal(c.v2Quantity(bad),null,bad);
  assert.equal(c.v2Quantity('0'),0);assert.equal(c.v2Quantity('0.001'),1);
  assert.equal(c.v2Quantity('999999999.999'),999999999999);
  assert.equal(c.v2Amount(c.v2Quantity('0.3')-c.v2Quantity('0.1')),'0.2');
});
test('monthly data preserves zero months, including a valid 14-calendar-month interval',()=>{
  const {c}=context();
  const rows=c.v2Months([{day:'2026-02-03',quantity:2}],'quantity','2026-01-01','2026-03-31');
  assert.equal(JSON.stringify(rows),JSON.stringify([['2026-01',0],['2026-02',2],['2026-03',0]]));
  assert.equal(c.v2Months([],'quantity','2025-01-31','2026-02-01').length,14);
});
test('reset retains the first report choice instead of submitting an empty report name',async()=>{
  const {c,host,actions}=context();let requested;
  const form=c.v2Filter(host,[{name:'report',label:'报表',options:[['rescue','救助'],['adoption','领养']]},{name:'from',label:'日期'}],
    {from:'2026-12-01'},()=>{requested=form.elements.namedItem('report').value;});
  form.elements.namedItem('report').value='adoption';
  await actions.find(n=>n.textContent==='重置').work();
  assert.equal(requested,'rescue');assert.equal(form.elements.namedItem('from').value,'2026-12-01');
});
test('stocktake saves filled counts together without turning untouched blanks into zero',async()=>{
  const writes=[];
  const sheet={id:1,status:'DRAFT',created_by:1,creator:'管理员',material_name:'猫粮'};
  const lines=[{batch_id:11,batch_no:'A',book_quantity:'1.000',actual_quantity:null},{batch_id:12,batch_no:'B',book_quantity:'2.000',actual_quantity:null}];
  const view=context('stock-admin',async(url,method,data)=>{
    if(method==='PUT'){writes.push({url,data});return null;}
    if(url.includes('/counts/1'))return {sheet,lines};
    if(url.includes('/counts?'))return [sheet];
    return [];
  });
  view.run('stocktake.js');await settle();
  await view.actions.find(n=>n.textContent==='查看').work();
  const inputs=walk(view.host).filter(n=>n.className==='v2-quantity');
  assert.equal(inputs.length,2);inputs[0].value='0';await inputs[0].dispatchEvent({type:'input'});
  const form=walk(view.host).find(n=>n.tag==='form'&&walk(n).includes(inputs[0]));
  await form.submitWork();
  assert.equal(writes.length,1);assert.equal(writes[0].url,'/api/admin/stock/counts/1/batches');
  assert.equal(JSON.stringify(writes[0].data),JSON.stringify({items:[{batchId:11,quantity:'0'}]}));
  assert.equal(lines[1].actual_quantity,null);
  await assert.rejects(view.actions.find(n=>n.textContent==='保存并提交审核').work(),/未填写/);
});
