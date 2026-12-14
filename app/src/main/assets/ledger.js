'use strict';
const $ = s=>document.querySelector(s);
const main=$('main'), header=$('header'), nav=$('nav'), layer=$('#layer');
const paths={
 menu:'M4 6h16M4 12h16M4 18h16',down:'m6 9 6 6 6-6',right:'m9 6 6 6-6 6',left:'m15 6-6 6 6 6',
 add:'M21 12a9 9 0 1 1-18 0 9 9 0 0 1 18 0M7.5 12h9M12 7.5v9',
 plus:'M5 12h14M12 5v14',close:'m6 6 12 12M6 18 18 6',more:'M12 5v.5M12 12v.5M12 19v.5',
 home:'m2 12 10-9 10 9M5 10v10h5v-6h4v6h5V10',
 wallet:'M20 8V5a2 2 0 0 0-2-2H5a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h13a2 2 0 0 0 2-2v-3M21 8H11v8h10zM15 12h.2',
 stats:'M12 3a9 9 0 1 1 0 18 9 9 0 0 1 0-18v18M12 12h9',
 pie:'M10 3a9 9 0 1 0 11 11H10zM14 2v8h8a9 9 0 0 0-8-8Z',
 book:'M5 4q0-1 2-1h12v18H7q-2 0-2-2zM5 18h14M10 3v8l2-2 2 2V3',
 eye:'M2 12Q12-3 22 12 12 27 2 12ZM15 12a3 3 0 1 1-6 0 3 3 0 0 1 6 0',
 hide:'m3 3 18 18M10 5q7-1 12 7l-3 4M5 8l-3 4q6 9 14 6',
 card:'M3 5H21V19H3ZM3 10h18M6 15h4',bank:'M2 9 12 3 22 9ZM5 12v6m7-6v6m7-6v6M3 21h18',
 transfer:'M3 8h17l-5-5M21 16H4l5 5',import:'M12 3v12m-5-5 5 5 5-5M4 15v5h16v-5',
 list:'M8 5h13M8 12h13M8 19h13M3 5h.2M3 12h.2M3 19h.2',
 search:'M17 10a7 7 0 1 1-14 0 7 7 0 0 1 14 0zm-2 5 6 6',
 moon:'M21 14A9 9 0 0 1 10 3a9 9 0 1 0 11 11Z',
 sun:'M17 12a5 5 0 1 1-10 0 5 5 0 0 1 10 0M12 2v2m0 16v2M2 12h2m16 0h2M5 5l1 1m12 12 1 1M5 19l1-1M18 6l1-1',
 food:'M4 3v6q3 4 6 0V3M7 3v18M18 21V3q-5 4-4 10h4',bus:'M4 18V6Q4 3 7 3H17Q20 3 20 6V18ZM4 12h16M7 15h.5M16 15h.5M7 18v3m10-3v3',
 bag:'M4 7h16l1 14H3zM9 9V6a3 3 0 0 1 6 0v3',gift:'M4 12h16v9H4ZM2 8h20v4H2ZM12 8v13M12 8Q2 8 6 3Q10 1 12 8Q22 8 18 3Q14 1 12 8',
 tick:'m4 12 5 5L20 6', clock:'M21 12a9 9 0 1 1-18 0 9 9 0 0 1 18 0M12 6v6l4 2'
};
function icon(name,size=22){
 return `<svg width="${size}" height="${size}" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="${name==='more'?3.6:2}" stroke-linejoin="round" stroke-linecap="round" aria-hidden="true"><path d="${paths[name]||paths.wallet}"/></svg>`;
}
const esc=s=>String(s==null?'':s).replace(/[&<>"']/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
const pad=n=>String(n).padStart(2,'0');
function day(t=Date.now()){
 const d=new Date(t);return `${d.getFullYear()}-${pad(d.getMonth()+1)}-${pad(d.getDate())}`;
}
const monthOf=t=>day(t).slice(0,7);
const dateAt=m=>new Date(m+'-01T00:00:00');
function shifted(m,i){const d=dateAt(m);d.setMonth(d.getMonth()+i);return monthOf(d)}
const timeText=t=>day(t)+'T'+pad(new Date(t).getHours())+':'+pad(new Date(t).getMinutes());
const dec=n=>(n/100).toFixed(2);
const fmt=n=>dec(n).replace(/\B(?=(\d{3})+\.)/g,',');
function cents(s,signed=false){
 if(!/^-?\d{1,12}(\.\d{1,2})?$/.test(s)||(!signed&&Number(s)<0))throw Error('请输入正确的金额，最多两位小数');
 return Math.round(Number(s)*100);
}
const sum=(xs,fn=x=>x.cents)=>xs.reduce((s,e)=>s+fn(e),0);
const sign=e=>e.type==='收入'?1:-1;
const categories=['餐饮','交通','购物','住房','学习','医疗','娱乐','通讯','人情','工资','退款','其他'];
const kinds=['信用账户','现金','网络账户','银行账户','其他账户'];
const display=a=>a==='微信'?'微信钱包':a;
const label=e=>e.sub||e.category;
const themed={auto:'跟随系统',light:'白天',dark:'黑夜'};
const colors=['#eb624c','#efbb38','#e3921b','#31acd1','#448bdb','#aa7bce','#40aa8b','#ec8caa'];
const incomeColors=['#099a90','#60bea4','#3081c6','#abbc5a','#899ee3'];
let data, page='home', month=monthOf(), filters=[0,0], collapsed=new Set(), detail='', shown=50;
let query='', typeFilter='全部', accountFilter='', periodFilter='', timer, sheetBack=null;
function api(op,o={}){
 const result=JSON.parse(window.Ledger.call(op,JSON.stringify(o)));
 if(result.error)throw Error(result.error);
 return result;
}
function load(){
 data=api('load');
 document.documentElement.classList.toggle('dark',data.dark);
 const map=new Map(data.accounts.map(a=>[a.name,a]));
 for(const a of map.values())a.balance=a.opening;
 for(const e of data.entries){
  e.month=monthOf(e.time);e.date=day(e.time);
  if(!map.has(e.account)){
   const a={name:e.account,kind:kinds[4],balance:0,opening:0,ceiling:0,due:''};
   map.set(e.account,a);data.accounts.push(a);
  }
  map.get(e.account).balance+=sign(e)*e.cents;
 }
 for(const x of data.transfers){
  if(map.has(x.src))map.get(x.src).balance-=x.cents;
  if(map.has(x.dest))map.get(x.dest).balance+=x.cents;
 }
}
function tip(s){clearTimeout(timer);$('#toast').textContent=s;timer=setTimeout(()=>$('#toast').textContent='',2300)}
function button(action,body,cl='',v='',title=''){
 return `<button type="button" class="${cl}" data-act="${action}" data-v="${esc(v)}" ${title?'aria-label="'+esc(title)+'"':''}>${body}</button>`;
}
const ico=(a,i,t,v='')=>button(a,icon(i),'ico',v,t);
const option=(a,t,v='',right=icon('right',16))=>button(a,`<span class="row">${rowIcon(a,v)}${esc(t)}</span><small class="row">${right}</small>`,'option between',v);
const panel=(s,cl='')=>`<section class="panel ${cl}">${s}</section>`;
const empty=s=>`<div class="empty">${esc(s)}</div>`;
const bullet=c=>`<i class="dot" style="background:${c}"></i>`;
function sheet(title,html,back=null){
 clearTimeout(timer);$('#toast').textContent='';
 sheetBack=back;layer.hidden=false;document.body.style.overflow='hidden';
 layer.innerHTML=`<div class="sheet" role="dialog" aria-modal="true" aria-label="${esc(title)}"><div class="between"><h2>${esc(title)}</h2>${ico('close','close','关闭')}</div>${html}</div>`;
}
function closeSheet(){dismissPick();if(data&&data.quick){api("exitQuick");return}layer.hidden=true;layer.innerHTML='';sheetBack=null;document.body.style.overflow=''}
function goBack(){
 if(!pop.hidden){dismissPick();return true}
 if(!layer.hidden){const fn=sheetBack;closeSheet();if(fn)fn();return true}
 if(page!=='home'){go('home');return true}return false;
}
function persist(op,o,message){
 api(op,o);closeSheet();load();render();if(message)tip(message);
}
function go(p){
 closeSheet();page=p;shown=50;query='';typeFilter='全部';periodFilter='';accountFilter='';
 render();window.scrollTo(0,0);
}
function render(){
 const titles={accounts:'账户',records:'交易流水',budget:'分类预算',settings:'设置',wallet:display(detail),pending:'待报销'};
 const primary=['home','accounts','stats'].includes(page);
 let h=primary?ico('menu','menu','菜单'):ico('back','left','返回');
 if(page==='stats'||page==='home'||page==='budget'){
  h+=`<div class="center grow">${ico('shift','left','上个月','-1')}${button('month',month,'month')}${ico('shift','right','下个月','1')}</div>`;
  h+=page==='stats'?ico('go','book','当月流水','records'):ico('theme',data.dark?'sun':'moon','切换主题');
 }else{
  h+=`<div class="grow">${button(page==='accounts'?'choose':'menu',esc(titles[page])+(page==='accounts'?icon('down',17):''),'title row')}</div>`;
  if(page==='accounts')h+=ico('account','add','新增账户')+ico('breakdown','pie','账户分布')+ico('more','more','更多');
  if(page==='wallet')h+=button('account','编辑账户','link',detail);
  if(page==='records')h+=ico('csv','import','导出 CSV')+ico('add','add','记一笔');
 }
 header.innerHTML=`<div class="toolbar">${h}</div>`;
 const active=['wallet','pending'].includes(page)?'accounts':primary?page:'home';
 nav.innerHTML='<div class="navin">'+['home','accounts','stats'].map((p,i)=>button('go',`<span>${icon(['home','wallet','stats'][i],24)}</span>`,active===p?'active':'',p,['首页','账户','统计'][i])).join('')+'</div>';
 main.innerHTML=({accounts,stats,home,records,budget,settings,wallet,pending})[page]();
}
function refreshLedger(){if(data&&data.quick)return;load();if(layer.hidden)render()}
function menu(){
 sheet('灵犀记账',option('go','交易流水','records')+option('go','账户管理','accounts')+option('go','收支统计','stats')+
 option('go','分类预算','budget')+option('import','智能导入')+option('csv','导出全部流水 CSV')+
 option('background','卡片背景')+option('theme','外观模式','',themed[data.theme])+option('go','自动记账设置','settings'));
}
function theme(){
 sheet('外观模式',Object.keys(themed).map(k=>option('setTheme',themed[k],k,data.theme===k?icon('tick'):'')).join(''));
}
function quickEditor(){
 const q=data.quick;
 const e=q.id?data.entries.find(x=>x.id===q.id):q;
 if(!e){tip('该笔流水已不存在');api('exitQuick');return}
 document.documentElement.classList.add('reviewing');
 const mode=q.sample?'识别自测':q.id?'编辑账目':q.source==='支付识别'?'核对账单':'快捷记账';
 const title=q.sample?'模拟账单，不会保存':q.source==='支付识别'?(q.cents?'已识别金额':'请补充金额'):'灵犀记账';
 const extra=grid([['标签','tag'],['角色','role'],['商家','merchant']].map(([t,k])=>field(t,input(k,e[k],'maxlength="48" placeholder="可选"'))).join(''))+
  `<label class="row" id="pending" style="display:${e.type==='收入'?'none':'flex'}"><input type="checkbox" name="pending" ${e.pending?'checked':''}>待报销</label>`;
 const contents=`<div class="reviewScroll">
   <div class="reviewMoney">
    <div class="between"><span class="row">${icon('yuan',17)} 账单金额</span><small class="row">${icon(q.cents?'tick':'note',15)} ${title}</small></div>
    <label class="row"><strong>¥</strong>${input('cents',e.cents?dec(e.cents):'','inputmode="decimal" placeholder="0.00" aria-label="账单金额" maxlength="15" required')}</label>
   </div>
   ${grid(field('收支类型',select('type',['支出','收入'],e.type))+field('账户',select('account',names(),e.account)))}
   ${grid(field('大类',select('category',Array.from(new Set(categories.concat(e.category||[]))),e.category))+field('小类',select('sub',[e.sub||''],e.sub||'',e.category)))}
   ${field('备注',input('note',e.note,'placeholder="补充备注"'))}
   ${field('日期与时间',input('when',timeText(e.time||Date.now()),'type="datetime-local" required'))}
   <details><summary class="row">${icon('tag',17)} 更多信息 ${icon('down',15)}</summary>${extra}</details>
   ${e.id?input('id',e.id,'type="hidden"'):''}
  </div><div class="reviewFooter">${button('close','取消','secondary')}<button class="primary center" type="submit">${icon('tick',19)}${q.sample?'完成自测':e.id?'保存修改':'确定记账'}</button></div>`;
 sheet(mode,`<form id="entry">${contents}</form>`);
}
function serviceState(h){
 const passive=h.monitoring===false;
 const live=!!h.live;
 const checking=h.mode==='CHECKING',waiting=h.mode==='WAITING';
 const setting=checking?'检测中':h.enabled===1?'已开启':h.enabled===0?'未开启':'无法读取';
 const changed=h.attempt>0 && h.on>=h.attempt && h.off>=h.on && h.enabled===0;
 let info='请在系统中选择「灵犀记账 2.2.3 · 支付识别」，开启服务本身。授权后，应用可读取支持的支付应用中的页面文字。';
 if(checking && h.flips>=4)info='最近一分钟内多次观察到无障碍开关变化，请查看本机诊断。';
 else if(checking)info='正在核对系统开关和服务连接，请稍候。';
 else if(h.mode==='UNKNOWN')info='系统状态暂时无法确认，请查看本机诊断或重新检测。';
 else if(live)info='可用模拟转账检查弹窗和编辑流程。自测不会写入账本。';
 else if(h.enabled===1)info='系统已开启，服务尚未连接。请稍等几秒，若仍未连接，可查看本机诊断。';
 else if(changed)info='本次检测到开关先开启、后关闭。请查看本机诊断，核对服务有没有连接过。';
 else if(h.attempt)info='当前未检测到服务连接。请核对所选版本及系统提示，或查看本机诊断。';
 if(passive){
  const recent=t=>t>0&&(!h.attempt||t>=h.attempt);
  if(live)info='已连接支付识别。可用模拟转账自测，不会写入账本。';
  else if(recent(h.bound))info='支付识别曾连接，随后断开。请在本机诊断中核对时间。';
  else if(recent(h.created))info='系统已创建服务，暂未收到连接成功回调。';
  else info='请在系统中开启「灵犀记账 2.2.3 · 支付识别」。授权后可读取支持的支付应用中的页面文字。';
 }
 if(h.listener&&!live&&!checking)info+=' 支付通知已连接，可辅助识别部分账单。';
 return `<div class="between"><h2>自动记账 · ${esc(h.label||(live?'已开启':'未连接'))}</h2>${button('diagnose','本机诊断 '+icon('right',15),'row healthLink')}</div>
 <div class="healthGrid">${passive?'<div>状态检测<strong>已暂停</strong></div>':`<div>无障碍开关<strong>${setting}</strong></div>`}<div>页面识别<strong class="${live?'in':''}">${live?'已连接':checking?'检测中':waiting?'连接中':'未连接'}</strong></div><div>支付通知<strong class="${h.listener?'in':''}">${h.listener?'已连接':checking?'检测中':'未连接'}</strong></div></div>
 <p class="muted checkText">${info}</p>
 <div class="row testActions">${button('system',live?'识别自测':'无障碍设置','primary grow',live?'demo':'access')}${button('recheck',passive?'刷新连接':'重新检测','secondary')}</div>
 ${option('monitorMenu','自动检测系统开关',passive?'off':'on',(passive?'关':'开')+icon('right',16))}`;
}
function monitorMenu(v){
 const on=v==='on';
 sheet('自动检测系统开关',`<p class="checkText">只影响状态显示，不会更改无障碍授权或停用支付识别。</p>
 ${option('setMonitor','关闭 · 仅看服务连接','off',on?'':icon('tick',18))}
 <p class="muted checkText">默认方式。应用不读取或监听系统开关。返回应用或刷新时更新连接状态，通知可能保留上次结果。</p>
 ${option('setMonitor','开启 · 监听开关变化','on',on?icon('tick',18):'')}
 <p class="muted checkText">沿用 2.2.2 的检测方式，读取开关并自动更新通知。切换方式后重新记录连接时间。</p>`);
}
function updateHealth(){
 const el=$('#healthCard');
 if(el)el.innerHTML=serviceState(api('health'));
}
function recognitionPanel(){
 return panel(`<div id="healthCard">${serviceState(api('health'))}</div>`);
}
function diagnose(){
 const h=api('health',{details:true});
 const line=(label,value)=>`<div class="between healthRow"><span class="muted">${esc(label)}</span><span>${esc(value)}</span></div>`;
 const time=t=>t?timeText(t).replace('T',' ')+':'+pad(new Date(t).getSeconds()):'未记录';
 const events=[['进入无障碍设置',h.attempt],['观察到开启',h.on],['观察到关闭',h.off],['服务创建',h.created],['连接成功',h.bound],['解除连接',h.unbound],['服务销毁',h.destroyed]]
  .filter(([,t])=>t>0&&(!h.attempt||t>=h.attempt)).sort((a,b)=>a[1]-b[1]);
 const summary=h.description||(h.live?'已连接':h.enabled===1?'已开启，尚未连接':h.enabled===0?'开关未开启':'未连接，开关状态未知');
 sheet('本机诊断',`<div class="healthReport">
 ${line('支付识别 2.2.3',summary)}
 ${line('无障碍服务回调',h.boundNow?'已连接':'未连接')}
 ${line('支付通知',h.listener?'已连接':'未连接')}
 ${h.monitoring===false?line('自动检测系统开关','已暂停'):line('最近 1 分钟开关变化',(h.flips||0)+' 次')}
 <p class="muted">${h.attempt?'从应用最近一次打开系统设置起':'本机最近记录'}，每项仅保留最后一次时间。${h.monitoring===false?'仅显示当前进程收到的服务回调，进程退出后清空。':'未记录的变化可能未被系统通知。'}</p>
 ${events.map(([label,t])=>line(label,time(t))).join('')||'<p>暂无服务记录</p>'}
 ${h.fault?line('最近处理异常',h.detail)+line('异常时间',time(h.fault)):''}
 ${h.exit?line('应用历史退出',h.reason)+line('退出时间',time(h.exit))+'<p class="muted">此记录可能来自旧版本或其他功能，无法单独证明开关关闭的原因。</p>':''}
 </div><p class="muted checkText">诊断仅保存在本机，不记录页面内容或支付金额。</p>
 ${!h.live?`<p class="checkText">如系统提示设置受限，请核对应用信息。也可以只用支付通知辅助记账，需要通知使用权并允许应用发送通知，仅支持含有效账单内容的通知。</p>${option('system','应用信息','notify')}${option('system','通知使用权','listener')}`:''}
 ${button('close','完成','primary healthDone')}`);
}
function settings(){
 return recognitionPanel()+panel(option('background','卡片背景')+option('theme','外观模式','',themed[data.theme])+option('review','识别后提醒方式','',data.review==='overlay'?'底部弹窗':'通知栏确认')+
 option('system','应用信息与通知权限','notify')+option('system','通知使用权','listener')+option('system','无障碍服务','access')+
 option('system','刷新今日收支通知','refresh'),'flush')+
 panel(option('import','智能导入')+option('csv','导出全部流水 CSV')+option('cleanup','检查误识别的通知'),'flush')+
 '<p class="muted">账本保存在本机。无障碍服务用于识别支付结果。通知使用权可辅助核对部分支付通知，确认后才记账。</p>';
}
function pencils(){
 const pencil=(id,x,y,flip,c1,c2,c3,lead)=>`<defs>
 <linearGradient id="${id}"><stop stop-color="${c1}"/><stop offset=".22" stop-color="${c2}"/><stop offset=".24" stop-color="${c3}"/><stop offset=".68" stop-color="${c3}"/><stop offset=".7" stop-color="${c2}"/><stop offset="1" stop-color="${c1}"/></linearGradient>
 </defs><g transform="translate(${x} ${y}) rotate(${flip})">
 <path d="M-24 93L0 0L24 93V380H-24Z" fill="#dca27f"/>
 <path d="M0 0L24 93V380H8L6 85Z" fill="#73422e" opacity=".42"/>
 <path d="M-24 93L0 0L-8 85Z" fill="#ffdbba" opacity=".38"/>
 <path d="M-8 32L0 0L8 32Q0 40-8 32" fill="${lead}"/>
 <path d="M-24 92Q-18 78-12 92Q-3 70 9 91Q19 78 24 94V380H-24Z" fill="url(#${id})"/>
 </g>`;
 return `<svg viewBox="0 0 720 180" preserveAspectRatio="xMidYMid slice" aria-hidden="true">
 <defs><linearGradient id="paper" x1="0" y1="1" x2="1" y2="0"><stop stop-color="#3d97cb"/><stop offset="1" stop-color="#70b7e9"/></linearGradient>
 <linearGradient id="gold"><stop stop-color="#b67529"/><stop offset=".48" stop-color="#efc976"/><stop offset="1" stop-color="#e1bc5e"/></linearGradient>
 <linearGradient id="shadow"><stop stop-opacity="0"/><stop offset=".6" stop-opacity=".78"/><stop offset="1" stop-opacity="0"/></linearGradient></defs>
 <rect width="720" height="180" fill="url(#paper)"/><path fill="url(#gold)" d="M300 0H720V180H423Z"/>
 <g transform="translate(360 90) rotate(-34)"><rect x="-54" y="-240" width="140" height="480" fill="url(#shadow)"/></g>
 ${pencil('azure',286,20,-34,'#074485','#1c7ec9','#2698ed','#1365af')}
 ${pencil('amber',449,175,146,'#834205','#ce8606','#ffbc13','#db9207')}</svg>`;
}
function hero(title,total,left,a,right,b,hidden=false,canHide=false){
 const value=hidden?'••••••':fmt(total).replace(/(\.\d\d)$/,'<em>$1</em>');
 return `<div class="hero ${cover.photo?'custombg':''}">${coverLayer(cover)}${button('background',icon('photo',18),'changeCover','', '更换卡片背景')}<small>${title}</small><div class="between"><strong class="big">${value}</strong>${canHide?ico('hide',hidden?'hide':'eye',hidden?'显示资产':'隐藏资产'):''}</div>
 <div class="between assets"><div><small>${left}</small>${hidden?'••••':fmt(a)}</div><div><small>${right}</small>${hidden?'••••':fmt(b)}</div></div></div>`;
}
function brand(a){
 const svg=body=>`<svg viewBox="0 0 32 32" width="27" height="27">${body}</svg>`;
 if(a.name==='其他')return '<span style="color:var(--soft)">'+icon('grid',21)+'</span>';
 if(a.name==='微信')return svg('<path fill="#78d646" d="M5 20C-6 9 12-2 21 8Q24 12 22 17Q18 23 9 21L4 24Z"/><path fill="#8be152" stroke="var(--card)" d="M27 26Q34 21 29 15C21 6 7 16 14 25Q18 29 24 27L29 30Z"/><g fill="#215533"><circle cx="8" cy="12" r="1.5"/><circle cx="16" cy="12" r="1.5"/><circle cx="18" cy="19" r="1.3"/><circle cx="25" cy="19" r="1.3"/></g>');
 if(a.name==='花呗')return svg('<path d="M9 5A13 13 0 1 0 20 4C38 22 4 32 9 5" fill="#13afe7"/><ellipse cx="14" cy="8" rx="4" ry="2.5" transform="rotate(35 14 8)" fill="#42cbfc"/>');
 if(a.name==='支付宝')return svg('<rect x="2" y="2" width="28" height="28" rx="7" fill="#2196f3"/><text x="16" y="23" font-size="20" fill="white" text-anchor="middle">支</text>');
 return `<span style="color:${a.kind===kinds[0]?'#db924d':'#50a9ef'}">${icon(a.kind===kinds[0]?'card':a.kind===kinds[3]?'bank':'wallet',24)}</span>`;
}
const masked=n=>data.hidden?'••••':fmt(n);
const owed=a=>a.kind===kinds[0]&&a.balance<0?-a.balance:0;
function accounts(){
 const list=data.accounts, debt=sum(list,owed), net=sum(list,a=>a.balance);
 const wait=data.entries.filter(e=>e.pending);
 let s=hero('净资产',net,'总资产',net+debt,'总负债',debt,data.hidden,true);
 s+=panel(button('go',`<span>待报销 <small>(${wait.length})</small></span><span class="row">${masked(sum(wait))} ${icon('right',16)}</span>`,'heading between','pending'),'flush');
 for(const kind of kinds){
  const group=list.filter(a=>a.kind===kind);
  if(!group.length)continue;
  const folded=collapsed.has(kind);
  let body=button('fold',`<span>${kind}</span><span class="row">${masked(sum(group,a=>a.balance))} ${icon(folded?'right':'down',16)}</span>`,'heading between',kind);
  if(!folded)for(const a of group){
   const due=owed(a)&&a.due?(a.due<day()?'<small class="out">已过还款日 · '+esc(a.due)+'</small>':'<small>还款日 '+esc(a.due)+'</small>'):'';
   const extra=a.ceiling?`<small>${owed(a)>a.ceiling?'透支 ':'可用额度 '}${masked(Math.abs(a.ceiling+a.balance))}</small>`:'';
   body+=button('wallet',`<span class="brand">${brand(a)}</span><span class="grow">${esc(display(a.name))}${due}</span><span class="right num">${masked(a.balance)}${extra}</span>`,'wallet row',a.name);
  }
  s+=panel(body,'flush');
 }
 return s+button('transfer','账户转账 / 还款','secondary full');
}
function wallet(){
 const a=data.accounts.find(a=>a.name===detail);
 const moves=data.transfers.filter(t=>t.src===detail||t.dest===detail);
 return panel(`<small>当前余额</small><div class="big">${masked(a.balance)}</div><small>期初余额　${masked(a.opening)}</small><div class="actions">${button('add','记一笔','primary',detail)}${button('transfer',a.kind===kinds[0]?'还款':'转账','secondary',detail)}</div>`)+
 (moves.length?panel('<div class="heading">转账记录</div>'+moves.map(x=>button('undo',`<span class="grow">${esc(x.src)} → ${esc(x.dest)}<small>${day(x.time)}</small></span>${masked(x.cents)}`,'row item',x.id)).join(''),'flush'):'')+
 groups(data.entries.filter(e=>e.account===detail));
}
function pending(){
 return panel('<small>在记一笔或编辑支出时勾选「待报销」。到账后点开该笔更改状态，收款可另记收入。</small>')+groups(data.entries.filter(e=>e.pending));
}
function summarize(entries,key){
 const map=new Map();
 for(const e of entries){
  const name=key(e)||'未填写';
  map.set(name,(map.get(name)||0)+e.cents);
 }
 return Array.from(map).sort((a,b)=>b[1]-a[1]);
}
function ring(title,items,palette,action='',mode='',pie=false){
 const total=sum(items,x=>x[1]);
 let cursor=0, segments='', legend='';
 items.forEach(([k,n],i)=>{
  const pct=total?100*n/total:0,color=palette[i%palette.length];
  segments+=`<circle cx="60" cy="60" r="53" pathLength="100" stroke="${color}" stroke-dasharray="${pct} ${100-pct}" stroke-dashoffset="${-cursor}" transform="rotate(-90 60 60)"/>`;
  cursor+=pct;
  const body=`${bullet(color)}<span class="grow cut">${esc(k)}</span><span>${fmt(n)}</span>`;
  legend+=action?button(action,body,'legend',mode+'|'+k):`<div class="legend">${body}</div>`;
 });
 const v=fmt(total);
 if(pie&&total)segments=segments.split('r="53"').join('r="29"');
 return `<div class="ringrow"><div class="donut"><svg viewBox="0 0 120 120" fill="none" stroke-width="${pie&&total?58:11}"><circle cx="60" cy="60" r="${pie&&total?29:53}" stroke="var(--track)"/>${segments}</svg><div ${pie&&total?'hidden style="display:none"':''}>${esc(title)}<span style="font-size:${Math.min(12,130/v.length)}px">${v}</span></div></div>
 <div class="grow" style="max-height:156px;overflow:auto">${legend||empty('暂无'+title.slice(1)+'数据')}</div></div>`;
}
const chartNames={ring:'环形图',pie:'饼图',ranked:'条形图',area:'面积图',line:'折线图',bars:'柱状图',table:'数据表'};
const chartTitles={share0:'支出构成',share1:'收入构成',m0:'逐月支出',m1:'逐月收入',m2:'月收支差',home:'支出趋势',compare:'对比统计'};
const chartTypes=id=>id.startsWith('share')?['ring','pie','ranked']:id==='compare'?['ranked','bars','table']:['area','line','bars'];
function chartType(id){
 const types=chartTypes(id),style=(data.charts||{})[id];
 return types.includes(style)?style:types[0];
}
function switcher(id){
 const current=chartType(id);
 return button('chartMenu',icon(current,16)+chartNames[current]+icon('down',12),'chartbtn row',id,'切换'+chartTitles[id]+'图表');
}
function chartMenu(id){
 const current=chartType(id);
 sheet(chartTitles[id]+' · 图表样式',chartTypes(id).map(type=>
  button('chartStyle',`<span class="row">${rowIcon('chartStyle',type)}${chartNames[type]}</span>${type===current?icon('tick',18):''}`,'option between',id+':'+type)
 ).join(''));
}
function chartStyle(v){
 const [id,type]=v.split(':');
 if(!chartTypes(id).includes(type))return;
 const styles={...data.charts,[id]:type};
 const top=main.querySelector('[data-plot="'+id+'"]').getBoundingClientRect().top;
 api('charts',{styles});data.charts=styles;closeSheet();render();
 const newTop=main.querySelector('[data-plot="'+id+'"]').getBoundingClientRect().top;
 window.scrollBy(0,newTop-top);
}
function plot(id,content,title=chartTitles[id]){
 return `<div data-plot="${id}"><div class="between plothead"><h3>${title}</h3>${switcher(id)}</div>${content}</div>`;
}
function distribution(i,entries){
 const id='share'+i,style=chartType(id),name=i?'收入':'支出',items=summarize(entries,dimension(i));
 const palette=i?incomeColors:colors;
 const total=sum(entries);
 if(style==='ranked'){
  const max=Math.max(1,items.length?items[0][1]:0);
  const rows=items.map(([k,n],j)=>button('bucket',
   `<div class="between"><span class="grow cut">${esc(k)}</span><small>${total?(100*n/total).toFixed(1):0}%</small>${fmt(n)}</div><div class="track"><i style="background:${palette[j%palette.length]};width:${100*n/max}%"></i></div>`,'rank',i+'|'+k)).join('');
  return plot(id,'<div class="ranklist">'+(rows||empty('暂无'+name+'数据'))+'</div>','总'+name+'　'+fmt(total));
 }
 return plot(id,ring('总'+name,items,palette,'bucket',i,style==='pie'),style==='pie'?'总'+name+'　'+fmt(total):chartTitles[id]);
}
function trend(points,ink,id,action='trend'){
 const style=chartType(id),bar=style==='bars',line=style==='line';
 const vals=points.map(p=>p.n),min=Math.min(0,...vals),max=Math.max(0,...vals);
 const y=n=>max===min?90:94-87*(n-min)/(max-min);
 const step=300/(vals.length-(bar?0:1));
 const x=i=>(i+(bar ? .5 : 0))*step;
 const baseline=`<path d="M0 ${y(0)}h300" stroke="var(--soft)" opacity=".35" stroke-dasharray="3 3" vector-effect="non-scaling-stroke"/>`;
 let art='';
 if(bar){
  art=baseline+vals.map((v,i)=>{
   const top=Math.min(y(v),y(0)),height=Math.abs(y(v)-y(0));
   return `<rect x="${x(i)-step*.23}" y="${top}" width="${step*.46}" height="${height}" rx="${Math.min(3,height/2)}" fill="${v<0?'var(--out)':ink}"/>`;
  }).join('');
 }else{
  let d='M0 '+y(vals[0]);
  for(let i=1;i<vals.length;i++){
   const mid=(i-.5)*step;
   d+=line?` L${x(i)} ${y(vals[i])}`:` C${mid} ${y(vals[i-1])} ${mid} ${y(vals[i])} ${x(i)} ${y(vals[i])}`;
  }
  art=(line?'':`<defs><linearGradient id="${id}" x1="0" y1="0" x2="0" y2="1"><stop stop-color="${ink}" stop-opacity=".59"/><stop offset="1" stop-color="${ink}" stop-opacity="0"/></linearGradient></defs><path d="${d} L300 100 H0Z" fill="url(#${id})"/>`)+
  (min<0||line?baseline:'')+`<path d="${d}" stroke="${ink}" stroke-width="2" vector-effect="non-scaling-stroke" fill="none"/>`;
 }
 const dots=line?vals.map((n,i)=>`<i style="left:${x(i)/3}%;top:${y(n)}%;border-color:${ink}"></i>`).join(''):'';
 return `<div class="chart ${style}"><div class="drawing"><svg viewBox="0 0 300 100" preserveAspectRatio="none">${art}</svg>${dots}</div>
 <div class="ticks">${points.map(p=>'<span>'+esc(p.name)+'</span>').join('')}</div>
 <div class="hit">${points.map(p=>button(action,'','',p.key,p.name+' '+fmt(p.n))).join('')}</div></div>`;
}
function comparison(names,totals,bars){
 const max=Math.max(1,...totals.map(Math.abs));
 const style=chartType('compare');
 if(style==='bars'){
  const hi=Math.max(0,...totals),lo=Math.min(0,...totals),span=hi-lo||1;
  const zero=hi===lo?100:100*hi/span;
  return plot('compare',`<div class="compareBars"><div class="base" style="top:${zero}%"></div>${totals.map((n,i)=>
   `<div class="col"><i style="top:${zero-Math.max(n,0)*100/span}%;height:${Math.abs(n)*100/span}%;background:${bars[i]}"></i></div>`).join('')}</div><div class="compareLabels">${names.map((t,i)=>`<span>${t}<br>${fmt(totals[i])}</span>`).join('')}</div>`);
 }
 return plot('compare',totals.map((n,i)=>`<div class="compare">${bullet(bars[i])}${names[i]}<div class="grow">${style==='ranked'?`<i style="background:${bars[i]};width:${100*Math.abs(n)/max}%"></i>`:''}</div><span>${fmt(n)}</span></div>`).join(''));
}
// Native scrolling cancels long press. Ignore the synthetic click only for that gesture.
let hold=null,afterHold=false;
function stopHold(){
 if(hold)clearTimeout(hold.timeout);
 hold=null;
}
document.addEventListener('pointerdown',e=>{
 stopHold();afterHold=false;
 const zone=e.target.closest('[data-plot]');
 if(!zone||!e.isPrimary||e.button!==0||e.target.closest('.chartbtn'))return;
 hold={id:e.pointerId,x:e.clientX,y:e.clientY,timeout:setTimeout(()=>{
  afterHold=true;hold=null;chartMenu(zone.dataset.plot);
 },480)};
});
document.addEventListener('pointermove',e=>{
 if(hold&&Math.hypot(e.clientX-hold.x,e.clientY-hold.y)>9)stopHold();
});
for(const name of ['pointerup','pointercancel','scroll'])document.addEventListener(name,stopHold,true);
document.addEventListener('contextmenu',e=>{if(e.target.closest('[data-plot]'))e.preventDefault()});
document.addEventListener('click',e=>{
 if(afterHold&&e.detail!==0){afterHold=false;e.preventDefault();e.stopImmediatePropagation()}
},true);


const monthEntries=()=>data.entries.filter(e=>e.month===month);
const dims=[['小类','大类','标签','角色','商家','账户'],['类别','标签','角色','商家','账户']];
function dimension(i){
 const k=dims[i][filters[i]];
 return e=>({'小类':label(e),'大类':e.category,'类别':e.category,'标签':e.tag,'角色':e.role,'商家':e.merchant,'账户':display(e.account)})[k]||'未填写';
}
function tabs(items,selected,action,prefix=''){
 return '<div class="tabs">'+items.map((x,i)=>button(action,x,i===selected?'on':'',prefix+i)).join('')+'</div>';
}
function stats(){
 const rows=monthEntries();
 const months=Array.from({length:6},(_,i)=>shifted(month,i-5));
 const monthsData=months.map(m=>{
  const list=data.entries.filter(e=>e.month===m);
  const inc=sum(list.filter(e=>sign(e)>0)), exp=sum(list.filter(e=>e.type==='支出'));
  return {key:m,name:Number(m.slice(5))+'月',values:[exp,inc,inc-exp]};
 });
 const totals=monthsData[5].values;
 const days=month===monthOf()?new Date().getDate():new Date(+month.slice(0,4),+month.slice(5),0).getDate();
 const inks=data.dark?['#d99391','#42b492','#88b1e7']:['#d65a50','#159e89','#5088d1'];
 const curve=i=>trend(monthsData.map(p=>({...p,n:p.values[i]})),inks[i],'m'+i);
 const names=['支出','收入','结余'];
 const bars=['#e8614b','#0c9b92','#90949e'];
 const foot=(i,n)=>`<div class="foot">${bullet(bars[i])}${names[i]} ${fmt(totals[i])}，日均 ${fmt(Math.round(totals[i]/days))}，${i===2?(totals[i]<0?'入不敷出':totals[i]===0?'收支平衡':'本月有结余'):'共计'+n+'笔'}</div>`;
 let html='';
 for(let i=0;i<2;i++){
  const entries=rows.filter(e=>e.type===names[i]);
  html+=panel(tabs(dims[i],filters[i],'dimension',i+'|')+distribution(i,entries)+
  '<hr>'+plot('m'+i,curve(i))+'<hr>'+foot(i,entries.length));
 }
 return html+panel(comparison(names,totals,bars)+'<hr>'+plot('m2',curve(2))+'<hr>'+foot(2));
}
function periods(){
 const period=data.period;
 let d=dateAt(shifted(month,1));d.setDate(0);
 if(month===monthOf())d=new Date();
 d.setHours(0,0,0,0);
 if(period==='周')d.setDate(d.getDate()-(d.getDay()+6)%7);
 if(period==='月')d.setDate(1);
 const result=[];
 for(let i=0;i<(period==='日'?7:6);i++){
  let end=new Date(d);
  if(period==='月')end.setMonth(end.getMonth()+1);
  else end.setDate(end.getDate()+(period==='周'?7:1));
  const entries=data.entries.filter(e=>e.time>=+d&&e.time<+end);
  result.unshift({key:+d,name:period==='月'?d.getMonth()+1+'月':day(d).slice(5).replace('-','/'),entries,n:sum(entries.filter(e=>sign(e)<0))});
  if(period==='月')d.setMonth(d.getMonth()-1);else d.setDate(d.getDate()-(period==='周'?7:1));
 }
 return result;
}
function home(){
 const rows=monthEntries(),inc=sum(rows.filter(e=>sign(e)>0)),out=sum(rows.filter(e=>sign(e)<0));
 return hero('本月结余',inc-out,'收入',inc,'支出',out)+
 panel([['add','plus','记一笔'],['import','import','智能导入'],['go','book','预算','budget'],['go','list','流水','records']].map(([a,i,t,v])=>button(a,icon(i,23)+t,'',v)).join(''),'shortcuts')+
 panel(`<div data-plot="home"><div class="between homeHead"><h3>${month===monthOf()?'今日支出　'+fmt(sum(rows.filter(e=>e.date===day()&&sign(e)<0))):'支出趋势'}</h3>${tabs(['日','周','月'],['日','周','月'].indexOf(data.period),'period')}${switcher('home')}</div>`+trend(periods(),'#759fd9','home','range')+'</div>')+
 `<div class="between section"><h2>最近流水</h2>${button('go','查看全部','link','records')}</div>`+groups(rows.slice(0,20));
}
function line(e){
 const badge=e.sub?subBadge(e.category,e.sub):categoryBadge(e.category);
 return button('edit',`${badge}<span class="grow"><span class="cut">${esc(label(e))}${e.pending?' · 待报销':''}</span><small class="cut">${esc([display(e.account),e.note||e.merchant].filter(Boolean).join(' · '))}</small></span><span class="num ${sign(e)>0?'in':'out'}">${sign(e)>0?'+':'−'}${fmt(e.cents)}</span>`,'item row',e.id);
}
function groups(rows){
 if(!rows.length)return empty('暂无流水');
 let html='',i=0;
 while(i<Math.min(rows.length,shown)){
  const date=rows[i].date,items=[];
  while(i<rows.length&&rows[i].date===date)items.push(rows[i++]);
  html+=panel(`<div class="between heading"><small>${date===day()?'今天':date}</small><small>收 ${fmt(sum(items.filter(e=>sign(e)>0)))}　支 ${fmt(sum(items.filter(e=>sign(e)<0)))}</small></div>`+items.map(line).join(''),'flush');
 }
 return html+(rows.length>i?button('next','显示更多','link full'):'');
}
function results(){
 const key=query.trim().toLowerCase();
 return groups(data.entries.filter(e=>(!periodFilter||e.month===periodFilter)&&(!accountFilter||accountFilter===e.account)&&
 (typeFilter==='全部'||typeFilter===e.type)&&[e.note,e.category,e.sub,e.merchant,e.tag,e.role,display(e.account)].join(' ').toLowerCase().includes(key)));
}
function records(){
 return panel(`<input id="search" placeholder="搜索备注、分类、账户、商家" type="search" value="${esc(query)}">
 <div class="between" style="margin-top:12px">${['全部','支出','收入'].map(x=>button('filter',x,(typeFilter===x?'secondary':'')+' compact',x)).join('')}${button('scope',periodFilter||'全部月份','link')}</div>`)+
 '<div id="results">'+results()+'</div>';
}
function budget(){
 const rows=monthEntries().filter(e=>sign(e)<0),plans=data.budgets.filter(b=>b.month===month);
 return panel('<div class="between"><h2>本月分类预算</h2>'+button('plan','新增预算','secondary compact')+'</div>')+
 (plans.length?panel(plans.map(b=>{
  const used=sum(rows.filter(e=>e.category===b.category)),pct=100*used/b.cents;
  return button('plan',`<div class="between"><b>${esc(b.category)}</b><span class="${pct>100?'out':''}">${fmt(used)} / ${fmt(b.cents)}</span></div><div class="track"><i style="width:${Math.min(100,pct)}%;${pct>100?'background:var(--out)':''}"></i></div>`,'full',b.category);
 }).join('')):empty('还没有设置预算'));
}
const field=(t,s)=>`<label><span class="fieldCaption">${icon(fieldIcons[t.split('（')[0]]||'note',14)}${t}</span>${s}</label>`;
const input=(key,v='',extra='')=>`<input name="${key}" value="${esc(v)}" ${extra}>`;
const price=(key,n,req=true)=>input(key,n==null?'':dec(n),'inputmode="decimal" placeholder="0.00" '+(req?'required':''));
Object.assign(paths,{
 photo:'M3 4h18v16H3zM3 16l5-5 4 4 3-3 6 6M17 8a1.5 1.5 0 1 1-3 0 1.5 1.5 0 0 1 3 0',
 outgoing:'M5 19 19 5M6 5h13v13',incoming:'M19 5 5 19M5 6v13h13',
 tag:'M3 3h9l10 10-9 9L3 12zM8 8h.1',
 grid:'M3 3h7v7H3zM14 3h7v7h-7zM3 14h7v7H3zM14 14h7v7h-7z',
 calendar:'M3 5h18v16H3zM3 10h18M8 3v4m8-4v4M8 15h1m5 0h1',
 yuan:'M6 4l6 7 6-7M5 11h14M6 15h12M12 11v10',
 user:'M16 7a4 4 0 1 1-8 0 4 4 0 0 1 8 0M4 21a8 7 0 0 1 16 0',
 shop:'M3 10l2-6h14l2 6M3 10q2 6 6 0 3 6 6 0 4 6 6 0M5 13v8h14v-8M10 21v-5h4v5',
 note:'M5 3h14v14l-4 4H5zM9 8h6M9 12h5M15 21v-4h4',
 phone:'M6 2h12v20H6zM11 18h2',med:'M9 3h6v6h6v6h-6v6H9v-6H3V9h6z',
 play:'M21 12a9 9 0 1 1-18 0 9 9 0 0 1 18 0M10 8l6 4-6 4z',
 undo:'M3 10h12a5 5 0 0 1 0 10H9M9 4l-6 6 6 6',
 bell:'M4 17h16l-2-4V9a6 6 0 0 0-12 0v4zM10 20q2 3 4 0',
 settings:'M4 6h6m4 0h6M4 12h10m4 0h2M4 18h2m4 0h10M10 4v4m6 2v4m-8 2v4',
 cloud:'M7 18h11a4 4 0 0 0 0-8A6 6 0 0 0 6 9a4.5 4.5 0 0 0 1 9Z',
 area:'M3 20V4M3 20h18M6 16l5-6 4 2 6-7v11z',
 line:'M3 19l6-9 5 4 7-10M4 21h17',
 bars:'M4 20V10h3v10zM11 20V4h3v16zM18 20v-7h3v7z',
 ranked:'M4 5h16v2H4zM4 11h12v2H4zM4 17h7v2H4z',
 ring:'M21 12a9 9 0 1 1-18 0 9 9 0 0 1 18 0M16 12a4 4 0 1 1-8 0 4 4 0 0 1 8 0',
 table:'M3 4h18v16H3zM3 10h18M3 15h18M10 4v16'
});
const categoryIcons={餐饮:'food',交通:'bus',购物:'bag',住房:'home',学习:'book',医疗:'med',娱乐:'play',通讯:'phone',人情:'gift',工资:'bank',退款:'undo',其他:'grid'};
const categoryColors=['#e88639','#469adb','#e36e98','#4fae98','#9273d9','#ee6466','#9671e2','#438acc','#d95d4c','#219a81','#419bab','#8493ab'];
const fieldIcons={收支类型:'transfer',金额:'yuan',大类:'grid',分类:'grid',小类:'list',账户:'wallet',日期与时间:'calendar',备注:'note',标签:'tag',角色:'user',商家:'shop',账户名称:'wallet',账户分组:'grid',期初余额:'yuan',信用额度:'card',下次还款日:'calendar',转出账户:'outgoing',转入账户:'incoming',预算金额:'yuan',月份:'calendar'};
const pickTitles={type:'收支类型',category:'大类',sub:'小类',kind:'账户分组',account:'账户',src:'转出账户',dest:'转入账户'};
let catalog={},cover={},draft=null;
const pop=document.createElement('div');
pop.id='picker';pop.hidden=true;document.body.appendChild(pop);
const isAccount=k=>['account','src','dest'].includes(k);
function categoryBadge(name){
 const c=categoryColors[categories.indexOf(name)]||'#8595aa';
 return `<span class="badge" style="color:${c};background:${c}20">${icon(categories.includes(name)?categoryIcons[name]:'grid',18)}</span>`;
}
function subBadge(cat,name){
 const opts=catalog[cat]||{};
 return `<span class="badge">${Object.prototype.hasOwnProperty.call(opts,name)?esc(opts[name]):icon(name?'tag':'list',17)}</span>`;
}
function choiceBadge(key,v,cat){
 if(isAccount(key))return '<span class="brand">'+brand(data.accounts.find(a=>a.name===v)||{name:v})+'</span>';
 if(key==='category')return categoryBadge(v);
 if(key==='sub')return subBadge(cat,v);
 if(key==='type')return `<span class="badge ${v==='支出'?'out':'in'}">${icon(v==='支出'?'outgoing':'incoming',18)}</span>`;
 return '<span class="badge">'+icon(['card','wallet','cloud','bank','grid'][kinds.indexOf(v)]||'wallet',18)+'</span>';
}
function rowIcon(a,v){
 if(a==='wallet')return choiceBadge('account',v);
 const name={records:'list',accounts:'wallet',stats:'stats',budget:'book',settings:'settings',auto:'phone',light:'sun',dark:'moon',notify:'bell',listener:'bell',access:'user',refresh:'undo',notification:'bell',overlay:'note'}[v]||
 ({import:'import',csv:'note',theme:'sun',review:'bell',monitorMenu:'settings',setMonitor:'settings',cleanup:'search',transfer:'transfer',hide:'eye',background:'photo',chartStyle:v})[a]||'grid';
 return '<span class="badge">'+icon(name,18)+'</span>';
}
function select(key,items,v,cat=''){
 const value=items.includes(v)?v:items[0]||'';
 return `<span class="selectbox">${input(key,value,'type="hidden"')}${button('pickField',choiceBadge(key,value,cat)+`<span class="grow cut">${esc(isAccount(key)?display(value):value||'请选择')}</span>`+icon('down',15),'row choice',key,pickTitles[key]+' '+(value||'可选'))}</span>`;
}
function pickList(k,cat,current){
 if(k==='sub'){
  const known=data.entries.filter(e=>e.category===cat&&e.sub).map(e=>e.sub);
  return Array.from(new Set([...Object.keys(catalog[cat]||{}),...known,current,''])).filter(x=>x!==undefined);
 }
 if(k==='category')return Array.from(new Set([...categories,current].filter(Boolean)));
 if(isAccount(k))return names();
 return k==='type'?['支出','收入']:kinds;
}
function dismissPick(){
 pop.hidden=true;pop.innerHTML='';
 const parent=$('#layer .sheet');if(parent){parent.inert=false;parent.removeAttribute('aria-hidden')}
}
function showChoices(k){
 clearTimeout(timer);$('#toast').textContent='';
 const f=$('#layer form'),cat=(f.elements.namedItem('category')||{}).value||'';
 const current=f.elements.namedItem(k).value;
 const options=pickList(k,cat,current);
 const tiles=['category','sub'].includes(k);
 const body=options.map(x=>button('chooseValue',choiceBadge(k,x,cat)+`<span>${esc(isAccount(k)?display(x):x||'不选小类')}</span>`+(x===current?icon('tick',16):''),'pickrow'+(current===x?' selected':''),x)).join('');
 const custom=k==='sub'?`<form id="customSub" class="row"><input name="custom" maxlength="48" placeholder="自定义小类" required> <button class="secondary" type="submit">添加</button></form>`:'';
 pop.hidden=false;
 pop.innerHTML=`<section class="sheet" role="dialog" aria-modal="true" data-key="${k}"><div class="between"><h2>${k==='sub'?esc(cat)+' · ':''}选择${pickTitles[k]}</h2>${ico('dismissPick','close','返回表单')}</div><div class="${tiles?'picktiles':'pickrows'}">${body}</div>${custom}</section>`;
 const parent=$('#layer .sheet');parent.inert=true;
}
function chooseValue(v){
 const k=$('#picker .sheet').dataset.key,f=$('#layer form'),field=f.elements.namedItem(k);
 const cat=(f.elements.namedItem('category')||{}).value;
 field.parentElement.outerHTML=select(k,[v],v,cat);
 dismissPick();
 if(k==='category'&&f.getAttribute('id')==='entry'){
  if(v!==cat)f.elements.namedItem('sub').parentElement.outerHTML=select('sub',[''],'',v);
  showChoices('sub');
 }
 f.elements.namedItem(k).dispatchEvent(new Event('change',{bubbles:true}));
}
function coverLayer(c){
 return c.photo?`<img alt="" src="data:image/jpeg;base64,${esc(c.photo)}" style="object-position:50% ${c.focus}%"><span class="veil" style="opacity:${c.shade/100}"></span>`:pencils();
}
function openBackground(c=cover){
 draft={...c};
 sheet('更换卡片背景',`<div class="hero preview ${c.photo?'custombg':''}">${coverLayer(c)}<small>预览</small><strong class="big">1,234.56</strong></div>
 <p class="muted">首页和账户页共用这张背景，照片仅保存在本机。</p>
 <div class="actions">${button('choosePhoto',icon('photo',18)+'从相册选择','secondary center')}${button('restore',icon('undo',18)+'恢复铅笔','secondary center')}</div>
 ${c.photo?`<label>画面上下位置<input type="range" id="focus" min="0" max="100" value="${c.focus}"></label>
 <label>背景暗度<input type="range" id="shade" min="15" max="80" value="${c.shade}"></label>`:''}
 ${button('applyCover','应用背景','primary full')}`);
}
function previewCover(){
 const c=api('cover',{draft:true});
 if(c.photo)openBackground({...c,focus:50,usingDraft:true});
}
function saveCover(){
 api('applyCover',{draft:!!draft.usingDraft,reset:!draft.photo,focus:draft.focus,shade:draft.shade});
 cover=api('cover');draft=null;closeSheet();render();tip('背景已更新');
}


const grid=s=>'<div class="grid">'+s+'</div>';
const form=(id,html,submit='保存')=>`<form id="${id}">${html}<button class="primary full" type="submit">${submit}</button></form>`;
const names=()=>data.accounts.map(a=>a.name);
function edit(e={},account='微信'){
 const expense=e.type!=='收入';
 const rows=grid(field('收支类型',select('type',['支出','收入'],e.type))+field('金额',price('cents',e.cents)))+
 grid(field('大类',select('category',Array.from(new Set(categories.concat(e.category||[]))),e.category))+field('小类',select('sub',[e.sub||''],e.sub||'',e.category||categories[0])))+
 grid(field('账户',select('account',names(),e.account||account))+field('标签',input('tag',e.tag,'maxlength="48" placeholder="可选"')))+
 field('日期与时间',input('when',timeText(e.time||Date.now()),'type="datetime-local" required'))+
 field('备注',input('note',e.note,'placeholder="可选"'))+
 grid([['角色','role'],['商家','merchant']].map(([t,k])=>field(t,input(k,e[k],'maxlength="48" placeholder="可选"'))).join(''))+
 `<label id="pending" class="row" style="display:${expense?'flex':'none'}"><input type="checkbox" name="pending" ${e.pending?'checked':''}>待报销</label>`+
 (e.id?'<small>来源　'+esc(e.source)+'</small>'+input('id',e.id,'type="hidden"'):'');
 sheet(e.id?'账目详情':'记一笔',form('entry',rows,e.id?'保存修改':'保存账目')+
 (e.id?button('remove','删除账目','out full option',e.id):''));
}
function accountForm(name){
 const a=data.accounts.find(x=>x.name===name),kind=a?a.kind:kinds[2];
 sheet(a?'编辑账户':'新增账户',form('acct',
 field('账户名称',input('name',name,'required maxlength="28" '+(a?'readonly':'')))+
 field('账户分组',select('kind',kinds,kind))+
 field('期初余额（欠款填负数）',input('opening',dec(a?a.opening:0),'required placeholder="例如 -500.00"'))+
 `<div id="credit" ${kind===kinds[0]?'':'hidden'}>${field('信用额度',price('ceiling',a?a.ceiling:0,false))}${field('下次还款日',input('due',a?a.due:'','type="date"'))}</div>`+
 '<p class="muted" style="margin-bottom:16px">当前余额按期初余额加上历次收支和转账计算。信用账户的负余额计入总负债。</p>'));
}
function transfer(name){
 const dest=data.accounts.find(a=>a.name===name&&a.kind===kinds[0]);
 const src=dest?'银行卡':name||'微信';
 sheet(dest?'信用账户还款':'账户转账',form('move',field('转出账户',select('src',names(),src))+
 field('转入账户',select('dest',names(),dest?name:names().find(n=>n!==src)))+field('金额',price('cents',dest?owed(dest):null))+
 field('日期与时间',input('when',timeText(Date.now()),'type="datetime-local" required'))+
 '<p class="muted" style="margin-bottom:15px">仅调整账户余额，不计入收入或支出。</p>','确认转账'));
}
function plan(cat){
 const b=data.budgets.find(x=>x.month===month&&x.category===cat);
 sheet(month+' 预算',form('planForm',field('分类',select('category',categories,cat))+field('预算金额（填 0 删除）',price('cents',b&&b.cents))));
}
function csv(){
 const row=xs=>xs.map(s=>'"'+String(s==null?'':s).replace(/^[=+@\-\t\r]/,"'$&").replace(/"/g,'""')+'"').join(',');
 const lines=[row(['时间','类型','大类','账户','金额','备注','来源','小类','标签','角色','商家','待报销','转入账户'])];
 for(const e of data.entries)lines.push(row([timeText(e.time).replace('T',' '),e.type,e.category,e.account,dec(e.cents),e.note,e.source,e.sub,e.tag,e.role,e.merchant,e.pending?'是':'否','']));
 for(const t of data.transfers)lines.push(row([timeText(t.time).replace('T',' '),'转账','',t.src,dec(t.cents),'','','','','','','',t.dest]));
 api('csv',{value:'\ufeff'+lines.join('\r\n')});
}
function confirmAction(title,body,action,v=''){
 sheet(title,'<p>'+esc(body)+'</p><div class="actions">'+button('close','取消','secondary')+button(action,'确定','primary danger',v)+'</div>');
}
function showList(title,rows){
 sheet(title,'<small>'+rows.length+' 笔　支出 '+fmt(sum(rows.filter(e=>sign(e)<0)))+'　收入 '+fmt(sum(rows.filter(e=>sign(e)>0)))+'</small>'+rows.map(line).join(''));
}
let imported=[],migrating=false;
const actions={
 chartMenu,chartStyle,pickField:showChoices,chooseValue,dismissPick,
 background:()=>openBackground(),choosePhoto:()=>api('choosePhoto'),
 restore:()=>openBackground({focus:50,shade:40}),applyCover:saveCover,
 close:closeSheet,back:()=>go(['wallet','pending'].includes(page)?'accounts':'home'),
 monitorMenu,setMonitor:v=>{api('monitor',{value:v==='on'});closeSheet();updateHealth();tip(v==='on'?'已开启自动检测':'已关闭自动检测')},
 diagnose,recheck:()=>{updateHealth();api('refresh');tip('已刷新连接状态')}, menu, go:v=>{const scope=page==='stats'&&v==='records';go(v);if(scope){periodFilter=month;render()}},
 theme,setTheme:v=>persist('theme',{value:v}),
 review:()=>sheet('识别提醒',option('setReview','底部弹窗','overlay')+option('setReview','通知栏确认','notification')),
 setReview:v=>persist('review',{value:v},'已保存'),system:v=>{api(v);if(v==='refresh')tip('已刷新')},
 shift:v=>{month=shifted(month,+v);render();window.scrollTo(0,0)},
 month:()=>sheet('选择月份',form('calendar',field('月份',input('month',month,'type="month" min="1900-01" max="9999-12" required')),'查看')+button('today','回到本月','link full')),
 today:()=>{month=monthOf();closeSheet();render()},
 period:v=>persist('period',{value:['日','周','月'][+v]}),
 range:v=>{const p=periods().find(x=>x.key===+v);if(p)showList(p.name+' 流水',p.entries)},
 trend:v=>{month=v;render();window.scrollTo(0,0)},
 dimension:v=>{const [i,j]=v.split('|');filters[i]=+j;render()},
 bucket:v=>{
  const i=+v[0],k=v.slice(2);
  showList(k,monthEntries().filter(e=>e.type===(i?'收入':'支出')&&dimension(i)(e)===k));
 },
 fold:v=>{if(collapsed.has(v))collapsed.delete(v);else collapsed.add(v);render()},
 hide:()=>persist('hidden',{value:!data.hidden}),
 choose:()=>sheet('选择账户',data.accounts.map(a=>option('wallet',display(a.name),a.name,masked(a.balance))).join('')),
 more:()=>sheet('账户选项',option('transfer','转账 / 还款')+option('hide',data.hidden?'显示资产':'隐藏资产')+option('background','卡片背景')+option('theme','外观模式','',themed[data.theme])),
 breakdown:()=>{
  if(data.hidden)return tip('请先点击眼睛显示资产');
  sheet('账户分布',ring('正余额',data.accounts.filter(x=>x.balance>0).map(a=>[display(a.name),a.balance]),incomeColors)+'<hr>'+
    ring('总负债',data.accounts.filter(owed).map(a=>[display(a.name),owed(a)]),colors));
 },
 wallet:v=>{detail=v;go('wallet')},account:accountForm,transfer,
 undo:v=>confirmAction('撤销转账','两个账户的余额将同步还原。','undoTransfer',v),
 undoTransfer:v=>persist('undoTransfer',{id:+v},'转账已撤销'),
 add:v=>edit({},v||'微信'),edit:v=>edit(data.entries.find(e=>e.id===+v)),
 remove:v=>confirmAction('删除账目','删除后无法恢复，确定删除这笔账目吗？','delete',v),
 delete:v=>persist('delete',{id:+v},'已删除'),
 cleanup:()=>{
  const rows=data.entries.filter(e=>e.source==='通知自动记账'&&/Bytes\/s|US|VPN|KiB\/s|HUAWEI WATCH/i.test(e.note));
  if(!rows.length)return tip('没有发现疑似误识别的通知');
  showList('疑似误识别，请逐笔核对',rows);
 },
 plan,csv,
 filter:v=>{typeFilter=v;shown=50;render()},scope:()=>{periodFilter=periodFilter?'':month;shown=50;render()},
 next:()=>{shown=main.querySelectorAll('.item').length+50;render()},
 pick:()=>api('pick'),
 import:()=>sheet('智能导入',button('pick','选择旧版 CSV 文件','secondary full')+'<p class="muted" style="margin:12px 0">也可以粘贴旧版导出的完整 CSV 文本，保留第一行表头。</p>'+form('parse',field('粘贴账单，每行一笔','<textarea name="raw" rows="6" required placeholder="微信 午餐 32.50&#10;工资收入 6500 银行卡"></textarea>'),'智能解析')),
 batch:()=>{
  const chosen=migrating?imported:Array.from(layer.querySelectorAll('.candidate:checked')).map(el=>imported[+el.value]);
  if(!chosen.length)throw Error('请选择要入账的记录');
  persist('batch',{list:chosen},'已入账 '+chosen.length+' 笔');imported=[];
 }
};
document.addEventListener('click',e=>{
 if(e.target===pop){dismissPick();return}
 if(e.target===layer){closeSheet();return}
 const b=e.target.closest('[data-act]');
 if(!b)return;
 try{actions[b.dataset.act](b.dataset.v)}catch(err){tip(err.message)}
});
document.addEventListener('input',e=>{
 if(e.target.id==='focus'||e.target.id==='shade'){
  draft[e.target.id]=+e.target.value;
  $('.preview img').style.objectPosition='50% '+draft.focus+'%';
  $('.preview .veil').style.opacity=draft.shade/100;
 }
 if(e.target.id==='search'){query=e.target.value;shown=50;$('#results').innerHTML=results()}
});
document.addEventListener('change',e=>{
 const el=e.target;
 if(el.name==='type'){
  $('#pending').style.display=el.value==='支出'?'flex':'none';
  const form=el.form, cat=form.elements.namedItem('category');
  if(!form.elements.namedItem('id')&&!form.elements.namedItem('sub').value&&
     ((el.value==='收入'&&cat.value==='餐饮')||(el.value==='支出'&&cat.value==='工资'))){
    const c=el.value==='收入'?'工资':'餐饮';
    cat.parentElement.outerHTML=select('category',categories,c);
  }
 }
 if(el.name==='kind')$('#credit').hidden=el.value!==kinds[0];
});
document.addEventListener('submit',event=>{
 event.preventDefault();
 const f=event.target, o={};
 for(const field of f.elements)if(field.name)o[field.name]=field.value.trim();
 try{
  switch(f.getAttribute('id')){
   case 'customSub':
    if(!o.custom)throw Error('请输入小类名称');
    chooseValue(o.custom);break;
   case 'calendar':
    if(!/^[1-9]\d{3}-(0[1-9]|1[0-2])$/.test(o.month))throw Error('请输入有效月份');
    month=o.month;closeSheet();render();break;
   case 'entry':{
    const old=data.entries.find(e=>e.id===+o.id);
    o.cents=cents(o.cents);if(!o.cents)throw Error('金额必须大于 0');
    o.id=+o.id||0;o.source=old?old.source:'手动记账';
    o.pending=o.type==='支出'&&f.elements.pending.checked?1:0;
    o.time=old&&timeText(old.time)===o.when?old.time:new Date(o.when).getTime();
    if(!Number.isFinite(o.time))throw Error('请选择日期');
    if(data.quick){
     if(f.dataset.saved==='1')break;
     o.source=old?old.source:data.quick.source;
     if(!old&&timeText(data.quick.time)===o.when)o.time=data.quick.time;
     api('save',o);
     f.dataset.saved='1';f.querySelector('[type=submit]').disabled=true;
     break;
    }
    if(page==='home')month=monthOf(o.time);
    persist('save',o,'已保存');break;
   }
   case 'acct':
    o.editing=f.elements.namedItem('name').readOnly;
    if(!o.name||(!o.editing&&names().some(n=>display(n)===display(o.name))))throw Error('请填写不重复的账户名称');
    o.opening=cents(o.opening,true);o.ceiling=o.kind===kinds[0]?cents(o.ceiling||'0'):0;
    if(o.kind!==kinds[0])o.due='';
    persist('account',o,'账户已保存');break;
   case 'move':
    if(o.src===o.dest)throw Error('请选择两个不同账户');
    o.cents=cents(o.cents);if(!o.cents)throw Error('转账金额必须大于 0');
    o.time=new Date(o.when).getTime();persist('transfer',o,'转账已记录');break;
   case 'planForm':
    persist('budget',{month,category:o.category,cents:cents(o.cents)},'预算已更新');break;
   case 'parse':
    if(/^(?:date,type,|"?时间"?,)/.test(o.raw)){readCsv(o.raw);break}
    migrating=false;
    imported=api('parse',{value:o.raw});
    if(!imported.length)throw Error('未识别到金额，请检查账单');
    sheet('核对账单',imported.map((e,i)=>`<label class="row item"><input class="candidate" value="${i}" type="checkbox" checked><span class="grow">${esc(e.category)} · ${esc(e.account)}<small>${day(e.time)}　${esc(e.note)}</small></span>${esc(e.type)} ${fmt(e.cents)}</label>`).join('')+button('batch','确认入账','primary full'));
    break;
  }
 }catch(err){tip(err.message)}
});
try{catalog=api('catalog');load();if(data.quick)quickEditor();else{cover=api('cover');render()}}catch(err){main.textContent='账本读取失败，请重新打开应用。'+err.message}


// The original Android exporter uses ISO dates and quoted, potentially multiline notes.
function csvRows(text){
 const rows=[];let row=[],cell='',quoted=false;
 for(let i=0;i<text.length;i++){
  const c=text[i];
  if(c==='"'){
   if(quoted&&text[i+1]==='"'){cell+='"';i++}
   else quoted=!quoted;
  }else if(!quoted&&c===','){row.push(cell);cell=''}
  else if(!quoted&&(c==='\r'||c==='\n')){
   if(row.length||cell.trim())rows.push(row.concat(cell));
   row=[];cell='';
  }else cell+=c;
 }
 if(quoted)throw Error('请检查 CSV 的引号是否成对');
 if(row.length||cell.trim())rows.push(row.concat(cell));
 return rows;
}
function readCsv(text){
 try{
  const rows=csvRows(text.trim());
  const head=rows.shift()||[],legacy=head.join(',')==='date,type,category,account,amount,note,source';
  if(!legacy&&head.join(',')!=='时间,类型,大类,账户,金额,备注,来源,小类,标签,角色,商家,待报销,转入账户')
   throw Error('请选择灵犀记账导出的 UTF-8 CSV');
  const signature=e=>e.type==='转账'?JSON.stringify([timeText(e.time),e.src,e.dest,e.cents]):JSON.stringify([legacy?day(e.time):timeText(e.time),e.type,e.category,e.account,e.cents,e.note||'']);
  const count=new Map();
  for(const e of data.entries.concat(data.transfers.map(x=>({...x,type:'转账'})))){const k=signature(e);count.set(k,(count.get(k)||0)+1)}
  const list=[];let duplicates=0,skipped=0;
  for(const row of rows){
   if(row.length!==head.length){skipped++;continue}
   const [date,type,category,account,value,note,source,sub,tag,role,merchant,pending]=row;
   const move=!legacy&&type==='转账'&&row[12]&&account!==row[12];
   if((!move&&(!['支出','收入'].includes(type)||!category))||!account||!Number.isFinite(+value)||+value<=0||+value>999999999999){skipped++;continue}
   const time=new Date(date.length===10?date+'T12:00:00':date.replace(' ','T')).getTime();
   if(!Number.isFinite(time)||day(time)!==date.slice(0,10)){skipped++;continue}
   const e=move?{type,time,src:account,dest:row[12],cents:Math.round(+value*100)}:{time,type,category,account,cents:Math.round(+value*100),note,source:source||'CSV 导入',sub,tag,role,merchant,pending:pending==='是'?1:0};
   const k=signature(e);
   if(count.get(k)>0){count.set(k,count.get(k)-1);duplicates++;continue}
   list.push(e);
  }
  migrating=true;imported=list;
  const info=`<p>可导入 ${list.length} 笔，已跳过 ${duplicates} 笔重复记录及 ${skipped} 行无效数据。</p>
  <p class="muted">含 ${list.filter(e=>e.type==='转账').length} 笔账户转账。期初余额、额度和预算需另行设置。</p><hr>`;
  sheet('CSV 导入核对',info+list.slice(0,4).map(e=>`<p>${day(e.time)}　${esc(e.type==='转账'?e.src+' → '+e.dest:e.category)}　${e.type} ${fmt(e.cents)}</p>`).join('')+
  '<hr>支出 '+fmt(sum(list.filter(e=>e.type==='支出')))+'　收入 '+fmt(sum(list.filter(e=>sign(e)>0)))+
  (list.length?'<div class="actions">'+button('close','取消','secondary')+button('batch','确认导入','primary')+'</div>':''));
 }catch(e){tip(e.message)}
}
