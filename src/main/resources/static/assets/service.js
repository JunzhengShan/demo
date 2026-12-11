"use strict";

(async () => {
  try {
    await navigation();
    const admin = page === "service-admin";
    const prefix = admin ? "/api/admin/service" : "/api/volunteer/service";
    const host = find("#service-content");
    const stateLabel = {DRAFT:"草稿",PUBLISHED:"已发布",CANCELLED:"已取消",BOOKED:"已报名"};
    const formatMinutes = value => value == null ? "—" : Math.floor(value / 60) + " 小时 " + value % 60 + " 分钟";
    function section(title) {
      const box = text("section",null,"v2-section");
      box.append(text("h2",title));
      host.append(box);
      return box;
    }
    function table(headers, rows) {
      const scroll = text("div",null,"v2-scroll");
      const grid = text("table",null,"v2-table");
      const head = grid.createTHead().insertRow();
      headers.forEach(label => head.append(text("th",label)));
      const body = grid.createTBody();
      rows.forEach(row => {
        const tr = body.insertRow();
        row.forEach(value => tr.insertCell().append(value instanceof Node ? value : value ?? "—"));
      });
      if (!rows.length) {
        const cell = body.insertRow().insertCell();
        cell.colSpan = headers.length;
        cell.textContent = "暂无记录";
      }
      scroll.append(grid);
      return scroll;
    }
    function controls(...items) {
      const row = text("div",null,"v2-actions");
      row.append(...items);
      return row;
    }
    const dates = [{name:"from",label:"开始日期",type:"date"},{name:"to",label:"结束日期",type:"date"}];
    const schedule = section("服务任务");
    const list = text("div");
    const filters = document.createElement("form");
    filters.className = "v2-form";
    for (const spec of [...dates,{name:"role",label:"岗位",type:"search"}]) {
      const label = text("label",spec.label);
      const input = document.createElement("input");
      input.name = spec.name;
      input.type = spec.type;
      label.append(input);
      filters.append(label);
    }
    filters.append(text("button","查询","button"));
    const detail = section(admin ? "报名情况与服务记录" : "我的报名与服务档案");
    const detailBody = text("div");
    detail.append(detailBody);
    if (admin) detailBody.append(text("p","请选择任务查看报名人员。"));
    function navigator(number, hasNext, load) {
      const previous = action("上一页",() => load(number-1));
      const next = action("下一页",() => load(number+1));
      previous.disabled = number === 1;
      next.disabled = !hasNext;
      return controls(previous,text("span","第 "+number+" 页"),next);
    }
    const selected = {task:1,history:1};
    async function loadTasks(number = selected.task) {
      selected.task = number;
      const tasks = await api(prefix+"/tasks?"+param({...Object.fromEntries(new FormData(filters)),page:number}));
      list.replaceChildren(table(["任务","岗位","时间","地点及内容","名额","状态","操作"],tasks.slice(0,50).map(row => {
        const opts = admin ? [
          action("报名与工时",() => loadHistory(row.id,1)),
          ...(row.status === "CANCELLED" ? [] : [action("编辑",() => edit(row)),
            ...(row.status === "DRAFT" ? [action("发布",() => changeState(row,true))] : []),
            action("取消任务",() => editor("取消任务 · "+row.title,[],{},() => changeState(row,false)))])
        ] : [action("报名",async () => { await api(prefix+"/tasks/"+row.id+"/booking","POST"); await refresh(); })];
        return [row.title,row.role_name,date(row.starts_at)+" 至 "+date(row.ends_at),
          row.location+" · "+row.content,row.remaining+" / "+row.capacity,stateLabel[row.status],controls(...opts)];
      })),navigator(number,tasks.length>50,loadTasks));
    }
    async function loadHistory(id, number = selected.history) {
      selected.history = number;
      const path = admin ? "/tasks/"+id+"/bookings" : "/history";
      const result = await api(prefix+path+"?page="+number);
      const title = admin ? "任务 #"+id : "累计 "+formatMinutes(result.totals.minutes)+" · 完成 "+result.totals.completed+" 项";
      detailBody.replaceChildren(text("p",title),table(["任务 / 人员","时间","报名","签到","签退","有效工时","评价 / 异常","操作"],
        result.items.slice(0,50).map(row => {
          const opts = [];
          if (row.status === "BOOKED") {
            if (admin) {
              opts.push(action("修正工时",() => editor("修正工时",[
                {name:"minutes",label:"有效分钟",type:"number",required:true},{name:"reason",label:"原因",required:true,max:1000}
              ],{minutes:row.minutes},async input => {
                await api(prefix+"/bookings/"+row.id+"/correction","POST",{minutes:Number(input.minutes),reason:input.reason});
                await loadHistory(id);
              })));
              opts.push(action("修正记录",async () => {
                const rows = await api(prefix+"/bookings/"+row.id+"/corrections");
                const dialog=text("dialog",null,"panel");
                dialog.append(text("h2","工时修正记录"),table(["原值","新值","原因","经办人","时间"],
                  rows.map(value => [value.old_minutes,value.new_minutes,value.reason,value.operator,date(value.corrected_at)])),
                  action("关闭",() => dialog.close()));
                dialog.addEventListener("close",() => dialog.remove());
                document.body.append(dialog);
                dialog.showModal();
              }));
              if (row.minutes != null) opts.push(action("评价",() => editor("服务评价",[{name:"value",label:"评价",required:true,max:1000}],
                {value:row.evaluation},async input => { await api(prefix+"/bookings/"+row.id+"/evaluation","POST",input); await loadHistory(id); })));
            } else {
              const attendance = out => api(prefix+"/history/"+row.id+"/attendance?out="+out,"POST").then(refresh);
              if (!row.checked_in_at && row.minutes == null) opts.push(action("签到",() => attendance(false)));
              if (row.checked_in_at && !row.checked_out_at && row.minutes == null) opts.push(action("签退",() => attendance(true)));
              if (!row.checked_in_at && row.minutes == null) opts.push(action("取消报名",async () => {
                await api(prefix+"/tasks/"+row.task_id+"/booking?cancel=true","POST"); await refresh();
              }));
            }
          }
          return [admin ? row.public_name : row.title,date(row.starts_at),stateLabel[row.status],date(row.checked_in_at),
            date(row.checked_out_at),formatMinutes(row.minutes),[row.evaluation,row.anomaly].filter(Boolean).join(" · "),controls(...opts)];
        })),navigator(number,result.items.length>50,next => loadHistory(id,next)));
    }
    async function refresh() { await loadTasks(); if (!admin) await loadHistory(); }
    async function changeState(row,publish) {
      await api(prefix+"/tasks/"+row.id+"/state?publish="+publish,"POST");
      await loadTasks();
    }
    function edit(row) {
      const fields = [
        {name:"title",label:"任务名称",required:true,max:100},{name:"roleName",label:"岗位",required:true,max:80},
        {name:"startsAt",label:"开始时间（北京时间）",type:"datetime-local",required:true},
        {name:"endsAt",label:"结束时间（北京时间）",type:"datetime-local",required:true},
        {name:"capacity",label:"需求人数",type:"number",required:true},
        {name:"location",label:"地点",required:true,max:255},{name:"content",label:"工作内容",multiline:true,required:true,max:4000}
      ];
      return editor(row ? "编辑任务" : "新建任务",fields,row ? {
        ...row,roleName:row.role_name,startsAt:date(row.starts_at).replace(" ","T"),endsAt:date(row.ends_at).replace(" ","T")
      } : {},async input => {
        await api(prefix+"/tasks"+(row ? "/"+row.id : ""),row ? "PUT" : "POST",{...input,capacity:Number(input.capacity)});
        await loadTasks();
      });
    }
    if (admin) schedule.append(action("新建任务",() => edit(),"button"));
    schedule.append(filters,list);
    submit(filters,() => loadTasks(1));
    if (!admin) detail.append(action("导出工时证明",() => editor("出具工时证明",[
      {name:"from",label:"开始日期",type:"date",required:true},{name:"through",label:"结束日期",type:"date",required:true}
    ],{},async input => {
      const certificate = await api(prefix+"/certificates","POST",input);
      find("#service-certificate")?.remove();
      const box = section("志愿服务时长证明");
      box.id = "service-certificate";
      box.append(text("p","姓名 "+certificate.public_name),
        text("p","服务期间 "+certificate.from_date+" 至 "+certificate.through_date),
        text("p","有效工时 "+formatMinutes(certificate.minutes)),text("p","出具时间 "+date(certificate.issued_at)),
        text("p","证明编号 "+certificate.id),action("打印或另存为 PDF",() => window.print(),"button"));
      box.scrollIntoView();
    }),"button"));
    await refresh();
  } catch (error) { message(error.message,true); }
})();
