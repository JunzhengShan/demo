"use strict";

const donationMine="/api/me/donations", donationAdmin="/api/admin/donations", donationInbound="/api/donation/inbound";
const donationKinds=[[1,"资金"],[2,"物资"]];
const donationStates=["待审核","审核通过，待到账或收货","物资已接收，待正式入库","捐赠完成","已驳回","已撤回"];
const donationEvents={REGISTER:"提交登记",RESUBMIT:"驳回后重提",WITHDRAW:"撤回",APPROVE:"审核通过",
  REJECT:"审核驳回",CONFIRM_FUNDS:"人工确认到账",CONFIRM_GOODS:"确认收货",REQUEST_INBOUND:"生成关联入库单",
  INBOUND_REJECT:"关联入库驳回",INBOUND_COMPLETE:"正式入库完成",PUBLISH:"发布公示",UNPUBLISH:"撤下公示"};
const donKind=value=>donationKinds.find(([code])=>code===Number(value))?.[1] ?? "—";
const donField=(name,label,opts={})=>({name,label,...opts});
const donRange=[donField("from","起日",{type:"date"}),donField("to","止日",{type:"date"})];
const donKindFilter=donField("kind","类型",{options:[["","全部"],...donationKinds]});
const donStatusFilter=donField("status","状态",{options:[["","全部"],...donationStates.map((label,i)=>[i,label])]});
const optionalInputs=values=>Object.fromEntries(Object.entries(values).map(([key,value])=>[key,value==="" ? null : value]));

async function donationForm(host,kind,old=null) {
  const box=panel(host,old ? "补充并重新提交" : donKind(kind)+"捐赠登记");
  const picks=async type=>(await api(donationMine+"/choices/"+type)).map(v=>[v.id,v.label]);
  const general=[donField("contact","联系方式",{required:true,max:100}),donField("intent","用途或捐赠意向",{max:255}),
    donField("anonymous","匿名公示",{options:[["true","匿名"],["false","公开名称"]]}),
    donField("remarks","备注",{max:500,multiline:true})];
  const specific=kind===1 ? [donField("declaredAmount","登记金额（元）",{required:true,max:13})] : [
    donField("materialName","物资名称",{required:true,max:100}),
    donField("categoryId","物资类别",{required:true,options:await picks("MATERIAL_CATEGORY")}),
    donField("declaredQuantity","登记数量",{required:true,max:13}),
    donField("unitId","计量单位",{required:true,options:await picks("MATERIAL_UNIT")}),
    donField("specification","规格",{required:true,max:100}),
    donField("productionDate","生产日期",{type:"date"}),donField("expiryDate","实际到期日（适用时）",{type:"date"}),
    donField("handoff","交接方式",{required:true,max:255})];
  const form=text("form",null,"record-editor");
  form.id="donation-register";
  const grid=text("div",null,"field-grid");
  const values={anonymous:old?.anonymous===false ? "false" : "true",...old};
  values.anonymous=String(values.anonymous);
  for (const spec of [...specific,...general]) grid.append(field(spec,values));
  const file=text("input"); file.type="file"; file.name="files"; file.multiple=true; file.accept="image/png,image/jpeg";
  const label=text("label","凭证（可选，最多 4 张 PNG 或 JPEG，每张不超过 5 MiB）");
  label.append(file);
  form.append(grid,label,text("button","提交捐赠登记","button"));
  box.append(form);
  submit(form,async input=>{
    delete input.files;
    const data={...optionalInputs(input),kind,anonymous:input.anonymous==="true",previousId:old?.id ?? null};
    const multipart=new FormData();
    multipart.append("data",new Blob([JSON.stringify(data)],{type:"application/json"}));
    for (const item of file.files) multipart.append("files",item);
    const result=await api(donationMine,"POST",multipart);
    location.assign("/my-donations.html?id="+result.id);
  });
  form.scrollIntoView({block:"start"});
}

async function donationHome(user) {
  for (const [kind,key] of [[1,"funds"],[2,"goods"]]) {
    const dock=find("#donation-"+key+"-entry");
    if (!user.authenticated) dock.append(link("登录后登记","/login.html","button secondary"));
    else if (user.permissions.includes("donation:submit")) dock.append(action("登记"+donKind(kind)+"捐赠",async ()=>{
      const host=find("#donation-form"); host.replaceChildren();
      await donationForm(host,kind);
    },"button"));
  }
}

function donationList(host,user,admin,seeds={}) {
  const service=admin ? donationAdmin : donationMine;
  const listing=panel(host), extra=text("div",null,"subsection");
  extra.id="donation-detail";
  const filter=admin ? [donKindFilter,donStatusFilter,donField("q","捐赠人、编号或物资"),...donRange] : [donKindFilter,donStatusFilter];
  const load=records(listing,service,["编号","类型",...(admin ? ["捐赠账号"] : []),"登记","状态","提交时间","操作"], row=>[
    row.donationNo,donKind(row.kind),...(admin ? [row.donorName] : []),
    row.kind===1 ? row.declaredAmount+" 元" : row.materialName+" · "+row.declaredQuantity,
    status(donationStates[row.status]),date(row.createdAt),action("查看捐赠",()=>show(row.id))],filter,seeds);
  host.append(extra);
  async function show(id) {
    const [row,history,files]=await Promise.all([api(service+"/"+id),api(service+"/"+id+"/history"),api(service+"/"+id+"/attachments")]);
    extra.replaceChildren();
    const box=panel(extra,"捐赠详情 · "+row.donationNo);
    details(box,[["类型",donKind(row.kind)],["状态",donationStates[row.status]],["联系方式",row.contact],
      ["用途或意向",row.intent],["备注",row.remarks],["匿名公示",row.anonymous ? "是" : "否"],["上次申请 ID",row.previousId],
      ...(row.kind===1 ? [["登记金额（元）",row.declaredAmount],["实际到账（元）",row.actualAmount]] :
      [["登记物资",row.materialName],["登记数量",row.declaredQuantity],["登记规格",row.specification],["交接方式",row.handoff],
       ["实际接收物资",row.actualMaterial],["实际接收数量",row.actualQuantity===null ? null : row.actualQuantity+" "+row.actualUnit],
       ["实际规格",row.actualSpecification],["生产日期",row.actualProductionDate],["到期日",row.actualExpiryDate],["库位",row.storageLocation]]),
      ["审核意见",row.reviewNote],["审核时间",date(row.reviewedAt)],["实际确认时间",date(row.actualAt)],
      ["经办人员 ID",row.handlerId],["完成时间",date(row.completedAt)],["公示",row.published ? "已发布" : "未发布"]]);
    if (files.length) box.append(buttons(...files.map(file=>link("下载 "+file.fileName,service+"/files/"+file.id,"button secondary small"))));
    const perform=async(path,values,label)=>{ await api(service+"/"+id+path,"POST",values); await load(); await show(id); message(label); };
    const controls=[];
    if (!admin && row.status===0 && user.permissions.includes("donation:submit")) controls.push(action("撤回登记",()=>editor("撤回此捐赠登记",[],{},
      ()=>perform("/withdraw",undefined,"捐赠登记已撤回"))));
    if (!admin && row.status===4 && user.permissions.includes("donation:submit")) controls.push(action("补充后重新提交",async ()=>{
      const editorSlot=text("div"); extra.append(editorSlot); await donationForm(editorSlot,row.kind,row);
    }));
    if (admin && row.status===0 && user.permissions.includes("donation:review") && row.donorId!==user.id) {
      for (const approved of [true,false]) controls.push(action(approved ? "审核通过" : "审核驳回",()=>editor(
        approved ? "审核通过，等待线下确认" : "驳回捐赠登记",[donField("reason",approved ? "意见" : "驳回原因",{required:!approved,max:500,multiline:true})],{},
        input=>perform("/review",{approved,...input},approved ? "捐赠审核通过，等待线下确认" : "捐赠已驳回"))));
    }
    if (admin && row.status===1 && user.permissions.includes("donation:confirm")) {
      const confirmed=[donField("receivedAt",row.kind===1 ? "实际到账时间" : "实际收货时间",{type:"datetime-local",required:true})];
      const spec=row.kind===1 ? [donField("amount","实际到账金额（元）",{required:true,max:13}),
        donField("note","凭证编号或到账备注",{required:true,max:500})] : [
        donField("materialId","库存物资档案 ID",{type:"number",required:true,min:1}),
        donField("quantity","实际接收数量（按档案单位）",{required:true,max:13}),donField("specification","实际规格",{required:true,max:100}),
        donField("productionDate","生产日期",{type:"date"}),donField("expiryDate","到期日期",{type:"date"}),
        donField("storageLocation","存放位置",{required:true,max:200}),donField("note","收货备注",{max:500})];
      if (row.kind===2) controls.push(link("查看库存物资档案与单位","/inventory.html","button secondary"));
      controls.push(action(row.kind===1 ? "人工确认到账" : "确认实际收货",()=>editor(
        row.kind===1 ? "核对并登记实际到账" : "核对物资与实际收货",[...confirmed,...spec],{},
        input=>perform(row.kind===1 ? "/funds" : "/goods",optionalInputs(input),row.kind===1 ? "到账已确认，捐赠完成" : "收货已确认，等待关联正式入库"))));
    }
    if (admin && row.status===2 && user.permissions.includes("donation:inbound:create")) controls.push(link("打开入库交接","/donation-staff.html","button secondary"));
    if (admin && row.status===3 && user.permissions.includes("donation:publish")) {
      controls.push(action(row.published ? "编辑公开信息" : "发布公示",()=>editor("审核公开范围",[
        ...(row.anonymous ? [] : [donField("publicName","公开名称",{required:true,max:50})]),
        donField("purpose","公开用途（请勿包含联系方式等隐私）",{required:true,max:255,multiline:true})],
        {publicName:row.publicName ?? row.donorName,purpose:row.publicPurpose},
        input=>perform("/publication",{published:true,...input},"捐赠公示已发布"))));
      if (row.published) controls.push(action("撤下公示",()=>editor("撤下该条公示",[],{},
        ()=>perform("/publication",{published:false},"捐赠公示已撤下"))));
    }
    if (controls.length) box.append(buttons(...controls));
    const historyTable=text("div");
    panel(extra,"捐赠处理历史").append(historyTable);
    table(historyTable,["时间","事件","处理意见","关联入库 ID"],
      history.map(item=>[date(item.createdAt),donationEvents[item.eventCode] ?? item.eventCode,item.note,item.inboundId]));
    box.scrollIntoView({block:"nearest"});
  }
  return show;
}

function staffDonations(host) {
  const load=records(host,donationInbound,["捐赠编号","物资","接收数量","入库单","操作"],row=>[
    row.donationNo,row.materialName,row.quantity+" "+row.unit,row.inboundId ?? "—",
    row.inboundStatus===0 ? "待入库审核" : action(row.inboundStatus===2 ? "重提关联入库" : "生成关联入库",()=>{
      editor("提交关联入库单 · "+row.donationNo,[],{},async ()=>{
        const result=await api(donationInbound+"/"+row.id,"POST");
        await load();
        message("已生成待审核入库单，ID "+result.id);
      });
    })]);
  host.append(link("库存入库单记录","/inventory.html?tab=my-inbound","text-link"));
}

function adminDonations(host,user) {
  const tabs=[
    ["review","捐赠审核",{status:0},"donation:admin:read"],
    ["funds","资金到账确认",{kind:1,status:1},"donation:admin:read"],
    ["goods","物资接收确认",{kind:2,status:1},"donation:admin:read"],
    ["ledger","捐赠台账",{},"donation:admin:read"],
    ["publications","捐赠公示",{status:3},"donation:admin:read"],
    ["stats","捐赠统计",{},"donation:stats"]
  ].filter(row=>user.permissions.includes(row[3]));
  function open(key) {
    const found=tabs.find(row=>row[0]===key) ?? tabs[0];
    if (!found) { message("当前账号没有捐赠管理权限",true); return; }
    const header=text("header",null,"page-heading");
    header.append(text("h1",found[1]));
    host.replaceChildren(header);
    if (found[0]==="stats") {
      const box=panel(host), form=text("form",null,"horizontal"), results=panel(host,"统计结果");
      form.id="donation-stats-filter";
      form.append(...donRange.map(spec=>field(spec,{})),text("button","筛选","button secondary"));
      box.append(form);
      async function stats(filters={}) {
        const value=await api(donationAdmin+"/stats?"+param(filters));
        results.replaceChildren(text("h2","统计结果"));
        details(results,[["已完成捐赠笔数",value.totals.completed],["实际到账合计（元）",value.totals.funds],
          ["已完成物资捐赠笔数",value.totals.goods],["待处理捐赠数",value.totals.pending]]);
        const items=text("div");
        results.append(items);
        table(items,["库存物资","单位","已完成接收数量"],value.materials.map(row=>[row.materialName,row.unit,row.quantity]));
      }
      submit(form,stats); stats().catch(error=>message(error.message,true));
    } else donationList(host,user,true,found[2]);
  }
  const nav=find("#donation-nav");
  for (const [key,label] of tabs) nav.append(action(label,()=>open(key),""));
  if (user.permissions.includes("donation:inbound:create")) nav.append(link("入库交接","/donation-staff.html"));
  nav.append(link("管理工作台","/admin.html","section-back"));
  open(routeOptions().get("tab"));
}

(async()=>{
  try {
    const user=await navigation(), root=find("#donation-content");
    if (page==="donation") await donationHome(user);
    if (page==="donation-public") records(root,"/api/public/donations",
      ["公开名称","类型","实收","完成日期","公开用途"],row=>[
        row.publicName,donKind(row.kind),row.kind===1 ? row.actualAmount+" 元" : row.materialName+" · "+row.quantity+" "+row.unit,
        date(row.completedAt),row.purpose],[donField("month","完成月份",{type:"month"})]);
    if (page==="my-donations") {
      const show=donationList(root,user,false);
      const id=routeOptions().get("id");
      if (/^[1-9]\d*$/.test(id ?? "")) await show(id);
    }
    if (page==="donation-admin") adminDonations(root,user);
    if (page==="donation-staff") staffDonations(root);
  } catch (error) { message(error.message,true); }
})();
