"use strict";

(async () => {
  try {
    const session = await navigation();
    const root = "/api/admin/stock";
    const current = v2Section("安全库存与批次有效期");
    current.append(text("p","按物资名称查库存，优先处理低库存与临期批次。","v2-muted"));
    const results = text("div");
    const loadAlerts = v2Loader(results);
    const categories = await api("/api/inventory/dictionaries/MATERIAL_CATEGORY");
    const filter = v2Filter(current,[
      {name:"material",label:"物资",lookup:v2MaterialChoices},
      {name:"category",label:"分类",options:[["","全部"],...categories.map(row=>[row.id,row.label])]},
      {name:"batch",label:"批次",lookup:v2BatchChoices},
      {name:"from",label:"到期日起",type:"date"},{name:"to",label:"到期日止",type:"date"},
      {name:"low",label:"安全库存",options:[["","全部"],["true","仅低库存"]]}
    ],{},alerts);
    current.append(link("维护物资安全库存","/inventory.html?tab=materials","button secondary"),results);
    async function alerts(number = 1) {
      return loadAlerts(() => api(root+"/alerts?"+param({...Object.fromEntries(new FormData(filter)),page:number})),rows => {
        v2Page(results,rows,["物资","类别","总库存","可领用","过期","安全下限","批次","批次余额","有效期"],row => {
          const low = status(row.safety_stock+(row.low_stock ? " · 低库存" : ""));
          if (row.low_stock) low.classList.add("negative");
          return [row.material_name+" #"+row.material_id,row.category_name,row.total,row.available,row.expired,
            low,row.batch_no || "—",row.remaining_quantity,
            !row.batch_id ? "—" : !row.expiry_date ? "无到期限制" : row.expiry_status==="NORMAL"
              ? row.expiry_date+" · 正常" : buttons(text("span",row.expiry_date),v2DueDate(row.expiry_date))];
        },number,alerts);
      });
    }
    const counts = v2Section("库存盘点单");
    const listing = text("div");
    const detail = v2Section("盘点报告");
    const loadList = v2Loader(listing);
    const loadDetail = v2Loader(detail);
    const state = {DRAFT:"草稿",SUBMITTED:"待审核",APPROVED:"已批准",REJECTED:"已驳回"};
    let activeId = null, dirty = false, saving = false;
    window.addEventListener("beforeunload",event => { if (dirty) { event.preventDefault(); event.returnValue=""; } });
    detail.append(text("p","选择盘点单后可直接在表格中填写实盘数量。空白表示未盘点，不会自动按零处理。","v2-muted"));
    counts.append(action("新建盘点单",() => {
      const dialog=text("dialog",null,"panel"), form=text("form");
      const errorText=text("p",null,"message error");
      errorText.hidden=true;
      errorText.setAttribute("role","alert");
      dialog.append(text("h2","选择要盘点的物资"),form);
      form.append(v2Lookup({name:"material",label:"物资",required:true,lookup:v2MaterialChoices}),
        text("p","盘点会保留当前批次快照。库存发生变化时，需要重新盘点。","v2-muted"),
        errorText,buttons(text("button","创建盘点单","button"),action("取消",()=>dialog.close())));
      submit(form,async input => {
        errorText.hidden=true;
        if (!input.material) throw new Error("请先搜索并选择物资");
        if (dirty) throw new Error("请先保存当前盘点的修改，再新建盘点单");
        const {id}=await api(root+"/counts?material="+input.material,"POST");
        dialog.close(); await Promise.all([list(),open(id)]);
      },error => {errorText.textContent=error.message;errorText.hidden=false;});
      dialog.addEventListener("close",()=>dialog.remove());
      document.body.append(dialog); dialog.showModal();
    },"button"),listing);
    async function list(number = 1) {
      return loadList(() => api(root+"/counts?page="+number),items => {
        v2Page(listing,items,["盘点单","物资","发起人","时间","状态","经办"],row => [
          "#"+row.id,row.material_name,row.creator,date(row.created_at),status(state[row.status]),action("查看",() => open(row.id))
        ],number,list);
      });
    }
    async function open(id, force = false) {
      if (saving) { message("正在保存实盘数量，请稍候。",true); return; }
      if (dirty && !force) {
        const confirm=editor("放弃当前未保存的盘点修改？",[],{},() => open(id,true));
        find("button:not([type=button])",confirm).textContent="放弃修改并切换";
        return;
      }
      dirty = false;
      activeId = id;
      return loadDetail(() => api(root+"/counts/"+id),({sheet,lines}) => {
        const canEdit = sheet.status === "DRAFT" && sheet.created_by === session.id;
        const canReview = sheet.status === "SUBMITTED" && sheet.created_by !== session.id;
        const grid = text("div"), summary=text("p",null,"v2-summary");
        const form=text("form"), feedback=text("p",null,"message");
        feedback.hidden=true; feedback.setAttribute("role","status");
        detail.replaceChildren(text("h2","盘点报告 #"+id+" · "+sheet.material_name),
          text("p",state[sheet.status]+" · 发起 "+sheet.creator+" · "+date(sheet.created_at),"v2-muted"));
        if (sheet.reviewer) detail.append(text("p","审核 "+sheet.reviewer+" · "+date(sheet.reviewed_at)+" · "+(sheet.review_note ?? "无备注")));
        detail.append(summary,form); form.append(grid,feedback);
        const inputs = new Map(), differences = new Map();
        function values() {
          return lines.map(row => {
            const raw = inputs.has(row.batch_id) ? inputs.get(row.batch_id).value : row.actual_quantity;
            return {row,raw,actual:raw==null || raw==="" ? null : v2Quantity(raw),book:v2Quantity(row.book_quantity)};
          });
        }
        function totals() {
          let missing=0,invalid=0,gain=0,loss=0;
          dirty=false;
          for (const {row,raw,actual,book} of values()) {
            if (raw==null || raw==="") missing++;
            else if (actual==null) invalid++;
            if (actual!=null) { gain+=Math.max(0,actual-book); loss+=Math.max(0,book-actual); }
            const difference=differences.get(row.batch_id);
            if (difference) {
              difference.textContent=actual==null ? "未填写" : (actual>book ? "+" : "")+v2Amount(actual-book);
              difference.className=actual==null ? "v2-muted" : actual===book ? "" : "v2-difference";
            }
            if (inputs.has(row.batch_id)) {
              const original=row.actual_quantity==null ? null : v2Quantity(row.actual_quantity);
              if (actual!==original || (raw!=="" && actual==null)) dirty=true;
            }
          }
          summary.textContent="共 "+lines.length+" 个批次 · 未填 "+missing+" · 格式错误 "+invalid+
            " · 盘盈 "+v2Amount(gain)+" · 盘亏 "+v2Amount(loss)+(dirty ? " · 有未保存修改" : "");
          return {missing,invalid,gain,loss};
        }
        table(grid,["批次","有效期","账面数量","实盘数量","差异"],lines.map(row => {
          let actual=row.actual_quantity ?? "未填写";
          if (canEdit) {
            actual=text("input"); actual.type="text"; actual.inputMode="decimal";
            actual.className="v2-quantity"; actual.pattern="\\d{1,9}(\\.\\d{1,3})?";
            actual.setAttribute("aria-label",row.batch_no+" 实盘数量");
            actual.placeholder="尚未盘点"; actual.value=row.actual_quantity ?? "";
            actual.addEventListener("input",totals); inputs.set(row.batch_id,actual);
          }
          const delta=text("span"); differences.set(row.batch_id,delta);
          return [row.batch_no,row.expiry_date || "无到期限制",row.book_quantity,actual,delta];
        }));
        totals();
        if (canEdit) {
          const save=text("button","保存已填写数量","button");
          const send=action("保存并提交审核",()=>persist(true),"button secondary");
          form.append(text("p","支持最多三位小数。先保存草稿，再由另一位管理员审核库存差异。","v2-muted"),buttons(save,send));
          submit(form,()=>persist(false),error=>{feedback.textContent=error.message;feedback.hidden=false;});
          async function persist(sendForReview) {
            const counts=totals();
            feedback.hidden=true;
            if (counts.invalid) throw new Error("请检查数量格式：非负数，最多9位整数及3位小数");
            if (sendForReview && counts.missing) throw new Error("还有 "+counts.missing+" 个批次未填写，暂不能提交");
            const changed=values().filter(({row,actual})=>actual!=null && actual!==(row.actual_quantity==null ? null : v2Quantity(row.actual_quantity)))
              .map(({row,raw})=>({batchId:row.batch_id,quantity:String(raw)}));
            if (values().some(({row,raw})=>row.actual_quantity!=null && raw==="")) throw new Error("已填写的数量不能清空；确认为零时请明确输入 0");
            if (changed.length>5000) throw new Error("一次最多保存5000个批次，请分批保存");
            saving=true; save.disabled=true; send.disabled=true;
            inputs.forEach(input=>input.disabled=true);
            try {
              if (changed.length) await api(root+"/counts/"+id+"/batches","PUT",{items:changed});
              // Commit the local baseline immediately after a successful save, even if submission fails.
              for (const {row,raw,actual} of values()) if (actual!=null) row.actual_quantity=String(raw);
              dirty=false; totals();
              if (sendForReview) await api(root+"/counts/"+id+"/submit","POST");
              feedback.textContent=sendForReview ? "已提交，等待另一位管理员审核。" : "实盘数量已保存。";
              feedback.hidden=false;
            } finally {
              saving=false; save.disabled=false; send.disabled=false; inputs.forEach(input=>input.disabled=false);
            }
            await Promise.all([list(),sendForReview && activeId===id ? open(id,true) : null]);
          }
        } else if (sheet.status==="DRAFT") form.append(text("p","只有发起人可以编辑此草稿。","v2-muted"));
        if (canReview) {
          const diff=totals();
          form.append(buttons(...[true,false].map(approved => action(approved ? "批准并调整库存" : "驳回",
            () => editor(approved ? "确认调整：盘盈 "+v2Amount(diff.gain)+"，盘亏 "+v2Amount(diff.loss) : "驳回盘点",
              [{name:"note",label:"审核说明",required:!approved,max:1000}],{},async value => {
                await api(root+"/counts/"+id+"/review","POST",{...value,approved});
                await Promise.all([list(),alerts()]); if (activeId===id) await open(id,true);
              })))));
        }
        if (sheet.status==="SUBMITTED" && sheet.created_by===session.id) form.append(text("p","请由另一位管理员审核，发起人不能审核自己的盘点。","v2-muted"));
        detail.scrollIntoView({block:"nearest"});
      });
    }
    await Promise.all([alerts(),list()]);
  } catch (error) { message(error.message,true); }
})();
