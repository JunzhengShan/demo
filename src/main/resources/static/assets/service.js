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
      scroll.tabIndex = 0;
      scroll.setAttribute("role","region");
      scroll.setAttribute("aria-label","服务记录，可横向滚动");
      const grid = text("table",null,"v2-table");
      const head = grid.createTHead().insertRow();
      headers.forEach(label => { const th=text("th",label); th.scope="col"; head.append(th); });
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
    schedule.append(text("p",admin ? "先创建排班，再发布报名。时间均为北京时间。" : "选择适合的服务任务；报名后在下方完成签到和签退。时间均为北京时间。","v2-muted"));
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
    const scope = field({name:"scope",label:"任务范围",options:admin
      ? [["all","全部任务"],["upcoming","即将开始"],["finished","已结束"]]
      : [["upcoming","即将开始"],["booked","我的报名"],["all","全部任务"],["finished","已结束"]]},
      {scope:admin ? "all" : "upcoming"});
    filters.prepend(scope);
    const detail = section(admin ? "报名情况与服务记录" : "我的报名与服务档案");
    const detailBody = text("div");
    detail.append(detailBody);
    if (admin) detailBody.append(text("p","请选择任务查看报名人员。"));
    const loadTaskRegion = v2Loader(list);
    const loadHistoryRegion = v2Loader(detailBody);
    let activeTask = null;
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
      return loadTaskRegion(() => api(prefix+"/tasks?"+param({...Object.fromEntries(new FormData(filters)),page:number})),tasks => {
      list.replaceChildren(table(["任务","岗位","时间","地点及内容","剩余 / 总名额","状态","操作"],tasks.slice(0,50).map(row => {
        const state = v2TaskState(row);
        const opts = admin ? [
          action("报名与工时",() => loadHistory(row.id,1,row.title)),
          ...(!state.editable ? [] : [action("编辑",() => edit(row)),
            ...(row.status === "DRAFT" ? [action("发布",() => changeState(row,true))] : []),
            action("取消任务",() => editor("取消任务 · "+row.title,[],{},() => changeState(row,false)))])
        ] : [action(state.booking || "不可报名",async () => {
          await api(prefix+"/tasks/"+row.id+"/booking","POST"); await refresh(); message("报名成功，请按时参加服务。");
        })];
        if (!admin) opts[0].disabled = !state.canBook;
        const label = status(state.label);
        if (state.tone) label.classList.add(state.tone);
        return [row.title,row.role_name,date(row.starts_at)+" 至 "+date(row.ends_at),
          row.location+" · "+row.content,row.remaining+" / "+row.capacity,label,controls(...opts)];
      })),navigator(number,tasks.length>50,loadTasks));
      });
    }
    async function loadHistory(id, number = selected.history, title) {
      if (admin) activeTask = {id,title:title ?? (activeTask?.id===id ? activeTask.title : "任务 #"+id)};
      selected.history = number;
      const path = admin ? "/tasks/"+id+"/bookings" : "/history";
      return loadHistoryRegion(() => api(prefix+path+"?page="+number),result => {
      const caption = admin ? activeTask.title+" · #"+id : "累计 "+formatMinutes(result.totals.minutes)+" · 完成 "+result.totals.completed+" 项";
      detailBody.replaceChildren(text("p",caption,"v2-summary"),table(["任务 / 人员","时间","报名","签到","签退","有效工时","评价 / 异常","操作"],
        result.items.slice(0,50).map(row => {
          const opts = [];
          const allowed = v2Attendance(row);
          if (row.status === "BOOKED") {
            if (admin) {
              if (allowed.correct) opts.push(action("修正工时",() => editor("修正工时 · "+row.public_name,[
                {name:"minutes",label:"有效分钟",type:"number",required:true,max:Math.floor((v2Time(row.ends_at)-v2Time(row.starts_at))/60000)},
                {name:"reason",label:"原因",required:true,max:1000}
              ],{minutes:row.minutes},async input => {
                await api(prefix+"/bookings/"+row.id+"/correction","POST",{minutes:Number(input.minutes),reason:input.reason});
                if (activeTask?.id===id) await loadHistory(id);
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
              if (allowed.evaluate) opts.push(action("评价",() => editor("服务评价 · "+row.public_name,[{name:"value",label:"评价",required:true,max:1000}],
                {value:row.evaluation},async input => { await api(prefix+"/bookings/"+row.id+"/evaluation","POST",input); if (activeTask?.id===id) await loadHistory(id); })));
            } else {
              const attendance = out => api(prefix+"/history/"+row.id+"/attendance?out="+out,"POST").then(refresh);
              if (allowed.checkIn) opts.push(action("签到",() => attendance(false)));
              if (allowed.checkOut) opts.push(action("签退",() => attendance(true)));
              if (allowed.cancel) opts.push(action("取消报名",() => editor("取消报名 · "+row.title,[],{},async () => {
                await api(prefix+"/tasks/"+row.task_id+"/booking?cancel=true","POST"); await refresh();
              })));
              if (!opts.length) opts.push(text("span",allowed.hint,"v2-muted"));
            }
          }
          return [admin ? row.public_name : row.title,date(row.starts_at),stateLabel[row.status],date(row.checked_in_at),
            date(row.checked_out_at),formatMinutes(row.minutes),[row.evaluation,row.anomaly].filter(Boolean).join(" · "),controls(...opts)];
        })),navigator(number,result.items.length>50,next => loadHistory(id,next)));
      });
    }
    async function refresh() { await loadTasks(); if (!admin) await loadHistory(); }
    async function changeState(row,publish) {
      await api(prefix+"/tasks/"+row.id+"/state?publish="+publish,"POST");
      await loadTasks();
      if (activeTask?.id===row.id) await loadHistory(row.id);
    }
    function edit(row) {
      const fields = [
        {name:"title",label:"任务名称",required:true,max:100},{name:"roleName",label:"岗位",required:true,max:80},
        {name:"startsAt",label:"开始时间（北京时间）",type:"datetime-local",required:true},
        {name:"endsAt",label:"结束时间（北京时间）",type:"datetime-local",required:true},
        {name:"capacity",label:"需求人数",type:"number",min:1,max:500,required:true},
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
    filters.append(action("重置",() => {
      filters.reset();
      find("select[name=scope]",filters).value=admin ? "all" : "upcoming";
      return loadTasks(1);
    }),action("刷新任务与工时",async () => {
      await refresh();
      if (admin && activeTask) await loadHistory(activeTask.id);
    }));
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
