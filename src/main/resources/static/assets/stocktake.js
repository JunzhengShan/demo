"use strict";

(async () => {
  try {
    const session = await navigation();
    const root = "/api/admin/stock";
    const current = v2Section("安全库存与批次有效期");
    const results = text("div");
    const numeric = (name,label) => ({name,label,type:"number",min:1});
    const filter = v2Filter(current,[numeric("material","物资编号"),numeric("category","分类编号"),numeric("batch","批次编号"),
      {name:"from",label:"到期日起",type:"date"},{name:"to",label:"到期日止",type:"date"},
      {name:"low",label:"安全库存",options:[["","全部"],["true","仅低库存"]]}],{},alerts);
    current.append(link("维护物资安全库存","/inventory.html?tab=materials","button secondary"),results);
    async function alerts(number = 1) {
      const rows = await api(root+"/alerts?"+param({...Object.fromEntries(new FormData(filter)),page:number}));
      v2Page(results,rows,["物资","类别","总库存","可领用","过期","安全下限","批次","批次余额","有效期"],row => [
        row.material_name+" #"+row.material_id,row.category_name+" #"+row.category_id,row.total,row.available,row.expired,
        status(row.safety_stock+(row.low_stock ? " · 低库存" : "")),row.batch_no ? row.batch_no+" #"+row.batch_id : "—",
        row.remaining_quantity,row.expiry_date ? row.expiry_date+" · "+dueLabel[row.expiry_status] : dueLabel[row.expiry_status]
      ],number,alerts);
    }
    const counts = v2Section("库存盘点单");
    const listing = text("div");
    const detail = v2Section("盘点报告");
    const state = {DRAFT:"草稿",SUBMITTED:"待审核",APPROVED:"已批准",REJECTED:"已驳回"};
    detail.append(text("p","请选择盘点单查看快照和差异。"));
    counts.append(action("新建盘点单",() => editor("新建盘点单",[{...numeric("material","物资编号"),required:true}],{},async value => {
      const {id} = await api(root+"/counts?material="+value.material,"POST");
      await list();
      await open(id);
    }),"button"),listing);
    async function list(number = 1) {
      const items = await api(root+"/counts?page="+number);
      v2Page(listing,items,["盘点单","物资","发起人","时间","状态","经办"],row => [
        "#"+row.id,row.material_name,row.creator,date(row.created_at),status(state[row.status]),action("查看",() => open(row.id))
      ],number,list);
    }
    async function open(id) {
      const {sheet,lines} = await api(root+"/counts/"+id);
      const canEdit = sheet.status === "DRAFT" && sheet.created_by === session.id;
      const canReview = sheet.status === "SUBMITTED" && sheet.created_by !== session.id;
      const grid = text("div");
      detail.replaceChildren(text("h2","盘点报告 #"+id+" · "+sheet.material_name),
        text("p",state[sheet.status]+" · 发起 "+sheet.creator+" · "+date(sheet.created_at)));
      if (sheet.reviewer) detail.append(text("p","审核 "+sheet.reviewer+" · "+date(sheet.reviewed_at)+" · "+(sheet.review_note ?? "无备注")));
      detail.append(grid);
      table(grid,["批次","有效期","账面","实盘","差异","录入"],lines.map(row => [
        row.batch_no,row.expiry_date,row.book_quantity,row.actual_quantity,row.difference,
        canEdit ? action("录入实盘数",() => editor("录入 "+row.batch_no,[{name:"quantity",label:"数量（最多三位小数）",required:true}],
          {quantity:row.actual_quantity},async value => { await api(root+"/counts/"+id+"/batches/"+row.batch_id,"PUT",value); await open(id); })) : "—"
      ]));
      if (canEdit) detail.append(action("提交审核",async () => {
        await api(root+"/counts/"+id+"/submit","POST"); await list(); await open(id);
      },"button"));
      if (canReview) detail.append(buttons(...[true,false].map(approved => action(approved ? "批准并调整" : "驳回",
        () => editor(approved ? "批准库存调整" : "驳回盘点",[{name:"note",label:"审核说明",required:!approved,max:1000}],
          {},async value => { await api(root+"/counts/"+id+"/review","POST",{...value,approved}); await Promise.all([list(),alerts()]); await open(id); })))));
      detail.scrollIntoView({block:"nearest"});
    }
    await Promise.all([alerts(),list()]);
  } catch (error) { message(error.message,true); }
})();
