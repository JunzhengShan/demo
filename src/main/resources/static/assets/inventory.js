"use strict";

const inventoryPath = "/api/inventory";
const stockApi = (path, method, data) => api(inventoryPath + path, method, data);
const typeOptions = [[1,"正常领用"],[2,"过期处置"]];
const sourceOptions = [[1,"采购"],[2,"捐赠"]];
const stockStates = [[0,"待审核"],[1,"审核通过"],[2,"已驳回"]];
const materialStates = [[1,"启用"],[0,"停用"]];
const all = [["","全部"]];
const labelFor = (options,value) => options.find(([key]) => key === value)?.[1] ?? "—";
const choose = (name,label,options,required = false) => ({name,label,options,required});
const stockField = (name,label,extras = {}) => ({name,label,...extras});
const stockQuery = stockField("q","编号或物资名称",{max:80});
const materialFilter = stockField("material","物资 ID",{type:"number"});
const datesFilter = [stockField("from","开始日期",{type:"date"}),stockField("to","结束日期",{type:"date"})];
const quantityField = stockField("quantity","数量（最多三位小数）",{required:true,max:13});
const stockText = value => String(value ?? "—");
const choiceItems = rows => rows.map(row => [row.id,row.label]);
const ledgerKind = [["INBOUND","入库"],["OUTBOUND","正常领用"],["DISPOSAL","过期处置"],["STOCKTAKE","盘点调整"]];

function stockDetail(host,title) {
  host.replaceChildren(text("h2",title));
  host.hidden = false;
  host.scrollIntoView({block:"nearest"});
  return host;
}

function batchPicks(host,rows,estimated) {
  table(host,estimated ? ["批次","到期日","预计扣减"] : ["批次","实际扣减","执行时间"],
    rows.map(row => estimated ? [row.batchNo,date(row.expiryDate),stockText(row.quantity)]
      : [row.batchNo,stockText(row.quantity),date(row.createdAt)]));
}

function stockPreview(host,preview) {
  host.replaceChildren(text("p",preview.explanation),text("p",
    "业务日期 " + preview.businessDate + " · 可用 " + preview.available + " · 申请 " + preview.requested));
  const grid = text("div");
  host.append(grid);
  batchPicks(grid,preview.allocations,true);
}

async function inventoryPage() {
  const session = await navigation();
  const has = code => session.permissions.includes("inventory:" + code);
  const admin = session.roles.includes("ADMIN");
  const root = find("#inventory-content");
  const nav = find("#inventory-nav");
  const sections = [
    ["materials","物资档案与库存",has("read"),materials],
    ["batches","批次库存",has("read"),batches],
    ["my-inbound","我的入库记录",has("own:read"),host => documents(host,"inbound",true,false)],
    ["my-outbound","我的出库记录",has("own:read"),host => documents(host,"outbound",true,false)],
    ["inbound-review","入库待办",admin && has("inbound:review"),host => documents(host,"inbound",false,true)],
    ["outbound-review","出库待办",admin && has("outbound:review"),host => documents(host,"outbound",false,true)],
    ["inbound-ledger","入库台账",admin && has("ledger:read"),host => documents(host,"inbound",false,false)],
    ["outbound-ledger","出库台账",admin && has("ledger:read"),host => documents(host,"outbound",false,false)],
    ["movements","库存流水",admin && has("ledger:read"),movements]
  ].filter(tab => tab[2]);
  if (!sections.length) { root.append(text("p","当前账号没有物资库存访问权限。")); return; }
  async function open(key,seeds = {}) {
    const [id,title,,show] = sections.find(tab => tab[0] === key) || sections[0];
    for (const item of nav.children) {
      if (item.dataset.key === id) item.setAttribute("aria-current","page");
      else item.removeAttribute("aria-current");
    }
    const heading = text("header",null,"page-heading");
    heading.append(text("h1",title));
    const workspace = text("div");
    root.replaceChildren(heading,workspace);
    await show(workspace,seeds);
  }
  for (const [id,title] of sections) {
    const item = action(title,() => open(id),"");
    item.dataset.key = id;
    nav.append(item);
  }
  await open(routeOptions().get("tab"),{expired:selectedOption("expired",["true","false"])});

  async function materials(host) {
    const cats = choiceItems(await stockApi("/dictionaries/MATERIAL_CATEGORY"));
    const units = admin && has("material:manage") ? choiceItems(await stockApi("/dictionaries/MATERIAL_UNIT")) : [];
    const list = panel(host);
    const detail = panel(host);
    detail.hidden = true;
    const manage = admin && has("material:manage");
    if (manage) list.append(action("新增物资",() => editMaterial(), "button"));
    const load = records(list,inventoryPath + "/materials",
      ["物资","分类","单位","总库存","正常可领用","已过期","状态","操作"],row => [
        row.name + " · " + row.materialNo,row.category,row.unit,row.total,row.usable,row.expired,
        status(labelFor(materialStates,row.status)),action("详情",() => showMaterial(row.id))
      ],[stockQuery,choose("category","分类",[...all,...cats]),choose("status","状态",[...all,...materialStates])]);

    function editMaterial(row) {
      const specs = [
        stockField("name","物资名称",{required:true,max:100}),choose("categoryId","物资分类",cats,true),
        stockField("specification","规格",{required:true,max:100}),choose("unitId","计量单位",units,true),
        stockField("shelfLifeDays","默认保质期（天）",{type:"number"}),
        stockField("storageLocation","默认存放位置",{required:true,max:200}),
        stockField("safetyStock","安全库存下限",{required:true,max:13}),
        stockField("description","物资说明",{multiline:true,max:4000}),choose("status","状态",materialStates,true)
      ];
      editor(row ? "编辑物资" : "新增物资",specs,row || {status:1,safetyStock:"0"},async input => {
        await stockApi(row ? "/materials/" + row.id : "/materials",row ? "PUT" : "POST",input);
        if (row) await showMaterial(row.id);
        await load();
        message("物资档案已保存");
      });
    }
    async function showMaterial(id) {
      const row = await stockApi("/materials/" + id);
      stockDetail(detail,row.name);
      details(detail,[["物资编号",row.materialNo],["物资 ID",row.id],["分类",row.category],["规格",row.specification],
        ["默认保质期（天）",row.shelfLifeDays],["默认存放位置",row.storageLocation],["安全库存下限",row.safetyStock],
        ["物资说明",row.description],["业务日期",row.businessDate],["库存","总库存 " + row.total + " · 正常可领用 " + row.usable + " · 已过期 " + row.expired]]);
      detail.append(buttons(action("查看批次",() => open("batches",{material:row.id})),
        ...(manage ? [action("编辑物资",() => editMaterial(row))] : []),
        ...(has("inbound:apply") && row.status===1 ? [action("发起入库",() => documentEditor("inbound",row,null,load))] : []),
        ...(has("outbound:apply") && row.status===1 ? [action("发起出库",() => documentEditor("outbound",row,null,load))] : [])));
    }
  }

  function batches(host,seeds) {
    const list = panel(host);
    const detail = panel(host);
    detail.hidden = true;
    const load = records(list,inventoryPath + "/batches",
      ["批次号","物资","入库单","初始数量","批次余额","到期日","库位","操作"],row => [
        row.batchNo,row.materialName,row.inboundNo,row.initialQuantity,row.remainingQuantity,
        date(row.expiryDate) + (row.expired ? " · 已过期" : ""),row.storageLocation,
        action("批次详情",async () => {
          const batch = await stockApi("/batches/" + row.id);
          stockDetail(detail,batch.batchNo);
          details(detail,[["物资",batch.materialName],["入库单",batch.inboundNo],["生产日期",date(batch.productionDate)],
            ["到期日",date(batch.expiryDate)],["入库时间",date(batch.inboundAt)],
            ["初始数量",batch.initialQuantity],["批次余额",batch.remainingQuantity],["库位",batch.storageLocation]]);
          if (batch.expired && Number(batch.remainingQuantity)>0 && has("outbound:apply")) {
            detail.append(action("申请过期处置",async () => documentEditor("outbound",
              await stockApi("/materials/" + batch.materialId),{outboundType:2,targetBatchId:batch.id},load)));
          }
          if (admin && has("ledger:read")) detail.append(action("查看本批次流水",() => open("movements",{batch:batch.id})));
        })
      ],[stockQuery,materialFilter,choose("expired","批次有效期",[...all,["false","未过期"],["true","已过期"]])],seeds);
  }

  function documents(host,type,mine,pendingOnly) {
    const inbound = type === "inbound";
    const endpoint = "/" + type + "s";
    const review = !mine && admin && has(type + ":review");
    const list = panel(host);
    const detail = panel(host);
    detail.hidden = true;
    if (mine && has(type + ":apply")) {
      list.append(action(inbound ? "提交入库申请" : "提交出库申请",() => documentEditor(type,null,null,load),"button"));
    }
    const filters = [stockQuery,materialFilter,...datesFilter];
    if (!pendingOnly) filters.push(choose("status","审核状态",[...all,...stockStates]));
    if (!inbound) filters.push(choose("type","出库类型",[...all,...typeOptions]));
    const load = records(list,inventoryPath + endpoint,
      ["单据号","物资","类型","数量","申请人","申请时间","审核状态","操作"],row => [
        row.inboundNo ?? row.outboundNo,row.materialName,
        inbound ? labelFor(sourceOptions,row.sourceType) : labelFor(typeOptions,row.outboundType),
        row.quantity,row.applicant,date(row.createdAt),status(labelFor(stockStates,row.status)),
        action("查看单据",() => show(row.id))
      ],filters,{mine,status:pendingOnly ? 0 : selectedOption("status",["0","1","2"]),
        type:inbound ? "" : selectedOption("type",["1","2"])});
    const suffix = "?mine=" + mine;
    async function show(id) {
      const path = endpoint + "/" + id;
      const row = await stockApi(path + suffix);
      stockDetail(detail,row.inboundNo ?? row.outboundNo);
      details(detail,[["物资",row.materialName],["数量",row.quantity],["申请人",row.applicant],
        ["申请时间",date(row.createdAt)],["审核状态",labelFor(stockStates,row.status)],
        ["审核人",row.reviewer],["审核时间",date(row.reviewedAt)],["审核意见",row.reviewComment],
        ["上次驳回单据 ID",row.previousId],
        ...(inbound ? [["来源",labelFor(sourceOptions,row.sourceType)],["来源说明",row.sourceDescription],
          ["生产日期",date(row.productionDate)],["到期日",date(row.expiryDate)],["库位",row.storageLocation],["已入账批次 ID",row.batchId]]
          : [["出库类型",labelFor(typeOptions,row.outboundType)],["领用人",row.recipient],
            ["用途或处置原因",row.purpose],["指定批次",row.targetBatchNo]])]);
      if (row.previousId) detail.append(action("查看原驳回单",() => show(row.previousId)));
      if (!inbound && row.status===1) {
        detail.append(text("h3","实际批次分配"));
        const allocation = text("div");
        detail.append(allocation);
        batchPicks(allocation,await stockApi(path + "/allocations" + suffix),false);
      }
      if (!inbound && row.status===0) {
        detail.append(text("h3","预计批次分配"));
        const preview = text("div");
        detail.append(preview);
        stockPreview(preview,await stockApi(path + "/preview" + suffix));
      }
      if (row.status===2 && row.applicantId===session.id && has(type + ":apply")) {
        detail.append(action("补充后重提",async () => documentEditor(type,await stockApi("/materials/" + row.materialId),row,load)));
      }
      if (review && row.status===0) {
        if (row.applicantId===session.id) detail.append(text("p","本人提交的单据须由其他管理员审核。"));
        else {
          const perform = approved => editor(approved ? "确认审核通过" : "审核驳回",
            [stockField("reason",approved ? "审核意见" : "驳回原因",{required:!approved,multiline:true,max:500})],{},async request => {
              await stockApi(path + "/review","POST",{approved,reason:request.reason});
              await show(id);
              await load();
              message(approved ? "审核通过，库存已更新" : "已驳回，库存未变动");
            });
          detail.append(buttons(action("审核通过",() => perform(true),"button"),action("驳回",() => perform(false))));
        }
      }
    }
  }

  async function documentEditor(type,material,old,load) {
    const inbound = type === "inbound";
    const oldRow = old || {};
    const selectedMaterial = material?.id ?? "";
    const titled = material ? " · " + material.name : "";
    const dialog = text("dialog",null,"panel");
    const title = text("h2",(inbound ? "入库申请" : "出库申请") + titled);
    title.id = "inventory-application-title";
    dialog.setAttribute("aria-labelledby",title.id);
    const form = text("form");
    const error = text("p",null,"message error");
    error.setAttribute("role","alert");
    error.hidden = true;
    const previewHost = text("section");
    const specs = [stockField("materialId","物资 ID",{type:"number",required:true}),quantityField];
    if (inbound) specs.push(choose("sourceType","入库来源",sourceOptions,true),
      stockField("sourceDescription","来源说明",{required:true,max:255}),stockField("productionDate","生产日期",{type:"date"}),
      stockField("expiryDate","到期日",{type:"date"}),stockField("storageLocation","存放位置",{required:true,max:200}));
    else specs.push(choose("outboundType","出库类型",typeOptions,true),stockField("purpose","用途或处置原因",{required:true,max:4000,multiline:true}),
      stockField("targetBatchId","过期处置批次 ID",{type:"number"}));
    if (!inbound && admin) {
      const people = choiceItems(await stockApi("/recipients"));
      specs.push(choose("recipientId","领用人",[["","本人"],...people]));
    }
    const values = {...oldRow,materialId:selectedMaterial,storageLocation:oldRow.storageLocation ?? material?.storageLocation};
    const save = text("button","提交申请","button");
    form.append(...specs.map(spec => field(spec,values)),previewHost,error);
    for (const name of ["materialId","targetBatchId"]) {
      const input = form.elements.namedItem(name);
      if (input) { input.min="1"; input.removeAttribute("max"); }
    }
    if (material) form.elements.materialId.readOnly = true;
    const payload = raw => {
      const data = {};
      for (const spec of specs) data[spec.name] = raw[spec.name] === "" ? null : raw[spec.name];
      if (!inbound && data.outboundType==="1") data.targetBatchId = null;
      if (oldRow.id) data.previousId = oldRow.id;
      return data;
    };
    const showError = err => { error.textContent=err.message; error.hidden=false; };
    const actions = buttons(save);
    if (!inbound) {
      const target = form.elements.targetBatchId;
      const update = () => {
        target.required = form.elements.outboundType.value === "2";
        target.closest("label").hidden = !target.required;
        previewHost.replaceChildren();
      };
      form.elements.outboundType.addEventListener("change",update);
      update();
      actions.append(action("查看可用库存",async () => {
        error.hidden = true;
        if (!form.elements.materialId.reportValidity() || !form.elements.quantity.reportValidity() || !target.reportValidity()) return;
        try {
          const input = payload(Object.fromEntries(new FormData(form)));
          stockPreview(previewHost,await stockApi("/availability?" + param({material:input.materialId,quantity:input.quantity,
            type:input.outboundType,target:input.targetBatchId})));
        } catch (err) { showError(err); }
      }));
    }
    form.append(actions);
    actions.append(action("取消",() => dialog.close()));
    submit(form,async input => {
      error.hidden = true;
      const result = await stockApi("/" + type + "s","POST",payload(input));
      dialog.close();
      await load();
      message("申请已提交，单据 ID " + result.id);
    },showError);
    dialog.append(title,form);
    dialog.addEventListener("close",() => dialog.remove());
    document.body.append(dialog);
    dialog.showModal();
  }

  function movements(host,seeds) {
    const list = panel(host);
    const audit = text("section");
    list.append(action("核对余额与流水",async () => {
      const result = await stockApi("/reconciliation");
      audit.replaceChildren(text("h3","库存一致性核对"));
      details(audit,[["批次数",result.batches],["流水数",result.movements],["批次余额差异",result.balanceMismatches],
        ["流水衔接差异",result.chainMismatches],["入库关联差异",result.approvedInboundMismatches],["出库关联差异",result.approvedOutboundMismatches]]);
    }),audit);
    records(list,inventoryPath + "/movements",["物资","批次号","来源单据","类型","变动","变动前","变动后","操作人","时间"],
      row => [row.materialName,row.batchNo,row.documentNo,labelFor(ledgerKind,row.businessType!=="OUTBOUND" ? row.businessType :
        row.outboundType===2 ? "DISPOSAL" : "OUTBOUND"),row.changeQuantity,row.beforeQuantity,row.afterQuantity,row.operator,date(row.createdAt)],
      [stockQuery,materialFilter,stockField("batch","批次 ID",{type:"number"}),choose("kind","流水类型",[...all,...ledgerKind]),...datesFilter],seeds);
  }
}

if (page === "inventory") inventoryPage().catch(error => message(error.message,true));
