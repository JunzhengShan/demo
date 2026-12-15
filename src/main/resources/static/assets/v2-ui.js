"use strict";

function v2Section(title, host = find("#v2-content")) {
  const section = text("section",null,"v2-section");
  section.append(text("h2",title));
  host.append(section);
  return section;
}

function v2Filter(section, specs, defaults, load) {
  const form = text("form",null,"v2-form");
  form.append(...specs.map(spec => spec.lookup ? v2Lookup(spec,defaults) : field(spec,defaults)),text("button","查询","button"));
  const initial = Object.fromEntries(specs.map(spec=>[spec.name,form.elements.namedItem(spec.name)?.value ?? ""]));
  form.append(action("重置",() => {
    form.reset();
    for (const spec of specs) {
      const input = form.elements.namedItem(spec.name);
      if (input && !spec.lookup) input.value = initial[spec.name];
    }
    form.dispatchEvent(new Event("reset-filters"));
    return load(1);
  }));
  section.append(form);
  submit(form,() => {
    if (form.querySelector(".v2-lookup select:disabled")) throw new Error("名称搜索尚未完成，请稍候选择后查询");
    return load(1);
  });
  return form;
}

function v2Page(host, rows, headings, render, number, load) {
  const grid = text("div");
  table(grid,headings,rows.slice(0,50).map(render));
  const prev = action("上一页",() => load(number-1));
  const next = action("下一页",() => load(number+1));
  prev.disabled = number <= 1;
  next.disabled = rows.length <= 50;
  host.replaceChildren(grid,buttons(prev,text("span","第 "+number+" 页 · 本页 "+Math.min(rows.length,50)+" 条"),next));
}

const dueLabel = {UPCOMING:"即将到期",DUE:"今日到期",OVERDUE:"逾期",PLANNED:"计划中",
  NORMAL:"正常",NEAR:"临期",EXPIRED:"已过期"};

// Only the most recent request may update this region, including errors and loading state.
function v2Loader(host) {
  let version = 0;
  return async function load(request, render, options = {}) {
    const current = ++version;
    host.setAttribute("aria-busy","true");
    if (!options.quiet) host.replaceChildren(loadingText());
    try {
      const result = await request();
      if (current === version) render(result);
    } catch (error) {
      if (current === version) {
        const notice = text("p",error.message,"queue-error");
        notice.setAttribute("role","alert");
        host.replaceChildren(notice,action("重新加载",() => load(request,render)));
      }
    } finally {
      if (current === version) host.removeAttribute("aria-busy");
    }
  };
}

let v2FieldId = 0;
function v2Lookup(spec) {
  const box = text("div",null,"v2-lookup");
  const id = "v2-lookup-"+(++v2FieldId);
  const caption = text("label",spec.label+(spec.required ? " *" : ""));
  caption.htmlFor = id;
  const query = text("input");
  query.type = "search";
  query.placeholder = "搜索名称或编号";
  query.setAttribute("aria-label","搜索"+spec.label);
  query.autocomplete = "off";
  const choices = text("select");
  choices.id = id;
  choices.name = spec.name;
  choices.required = !!spec.required;
  const hint = text("small","输入后从结果中选择","v2-muted");
  hint.setAttribute("role","status");
  let version = 0, timer;
  function clear() {
    const blank = text("option",spec.required ? "请选择" : "全部");
    blank.value = "";
    choices.replaceChildren(blank);
  }
  async function search() {
    const current = ++version;
    clear();
    choices.disabled = true;
    hint.textContent = "正在查找…";
    try {
      const rows = await spec.lookup(query.value.trim());
      if (current !== version) return;
      for (const [value,label] of rows) {
        const option = text("option",label);
        option.value = value;
        choices.append(option);
      }
      hint.textContent = rows.length ? "请选择匹配项；可继续输入缩小范围" : "没有匹配项，请调整关键词";
    } catch (error) {
      if (current === version) hint.textContent = error.message;
    } finally {
      if (current === version) choices.disabled = false;
    }
  }
  clear();
  query.addEventListener("input",() => {
    ++version;
    clearTimeout(timer);
    clear();
    choices.disabled = true;
    timer = setTimeout(search,200);
  });
  query.addEventListener("keydown",event => {
    if (event.key === "Enter") { event.preventDefault(); clearTimeout(timer); void search(); }
  });
  box.append(caption,query,choices,hint);
  queueMicrotask(() => {
    box.closest("form")?.addEventListener("reset-filters",() => {
      ++version; clearTimeout(timer); query.value=""; clear(); choices.disabled=false;
      hint.textContent="输入后从结果中选择";
    });
  });
  return box;
}

async function v2MaterialChoices(q) {
  if (/^[1-9][0-9]*$/.test(q)) {
    const row = await api("/api/inventory/materials/"+q);
    return [[row.id,row.name+" · "+row.unit+" · #"+row.id]];
  }
  const result = await api("/api/inventory/materials?"+param({q,size:30}));
  return result.items.map(row => [row.id,row.name+" · "+row.unit+" · #"+row.id]);
}

async function v2BatchChoices(q) {
  if (/^[1-9][0-9]*$/.test(q)) {
    const row = await api("/api/inventory/batches/"+q);
    return [[row.id,row.materialName+" · "+row.batchNo]];
  }
  const result = await api("/api/inventory/batches?"+param({q,size:30}));
  return result.items.map(row => [row.id,row.materialName+" · "+row.batchNo]);
}

function v2Today() {
  return new Intl.DateTimeFormat("sv-SE",{timeZone:"Asia/Shanghai",year:"numeric",month:"2-digit",day:"2-digit"}).format(new Date());
}
function v2Time(value) {
  if (!value) return NaN;
  const local = String(value).replace(" ","T");
  return Date.parse(/[zZ]$|[+-]\d\d:\d\d$/.test(local) ? local : local+"+08:00");
}
function v2TaskState(row) {
  const now = row.server_time ? v2Time(row.server_time) : Date.now();
  const start = v2Time(row.starts_at), end = v2Time(row.ends_at);
  if (row.status === "CANCELLED") return {label:"已取消",tone:"negative",editable:false};
  if (row.status === "DRAFT") return {label:"草稿",tone:"pending",editable:now<start};
  const editable = now < start;
  if (now > end) return {label:"已结束",tone:"",editable,booking:"已结束"};
  if (now >= start) return {label:"进行中",tone:"pending",editable,booking:"报名已截止"};
  if (row.own_status === "BOOKED") return {label:"即将开始",tone:"",editable,booking:"已报名"};
  if (Number(row.remaining)<=0) return {label:"即将开始",tone:"",editable,booking:"名额已满"};
  return {label:"即将开始",tone:"",editable,booking:"报名",canBook:true};
}
function v2Attendance(row) {
  const now = row.server_time ? v2Time(row.server_time) : Date.now();
  const start = v2Time(row.starts_at), end = v2Time(row.ends_at);
  const live = row.status === "BOOKED" && row.task_status === "PUBLISHED";
  return {
    checkIn:live && row.minutes == null && !row.checked_in_at && now>=start && now<=end,
    checkOut:live && row.minutes == null && !!row.checked_in_at && !row.checked_out_at && now>=start && now<=end+1800000,
    cancel:live && now<start,
    correct:live && now>end+1800000,
    evaluate:live && row.minutes!=null && now>end,
    hint:row.minutes!=null ? "服务已记录" : !live ? "报名已取消" : now<start ? "未到签到时间" : now>end+1800000 ? "请联系管理员补录" : "等待签到 / 签退"
  };
}

function v2DueDate(value) {
  if (!value) return "未设置";
  const days = Math.round((Date.parse(value+"T00:00:00Z")-Date.parse(v2Today()+"T00:00:00Z"))/86400000);
  const node = status(days<0 ? "逾期 "+(-days)+" 天" : days===0 ? "今日到期" : "还有 "+days+" 天");
  node.classList.add(days<0 ? "negative" : "pending");
  return node;
}

// Work in integer thousandths, matching DECIMAL(12,3); blank is never silently converted to zero.
function v2Quantity(value) {
  const raw = String(value).trim();
  if (!/^\d{1,9}(\.\d{1,3})?$/.test(raw)) return null;
  const [whole,fraction=""] = raw.split(".");
  return Number(whole)*1000+Number(fraction.padEnd(3,"0"));
}
function v2Amount(thousandths) { return (thousandths/1000).toFixed(3).replace(/\.?0+$/,"") || "0"; }

function v2Months(rows,field,from,through) {
  const counts = new Map();
  const start = new Date(from.slice(0,7)+"-01T00:00:00Z"), end = through.slice(0,7);
  for (let n=0;n<14 && start.toISOString().slice(0,7)<=end;n++,start.setUTCMonth(start.getUTCMonth()+1)) {
    counts.set(start.toISOString().slice(0,7),0);
  }
  for (const row of rows) {
    const month=String(row.day).slice(0,7);
    if (counts.has(month)) counts.set(month,counts.get(month)+Number(row[field]??0));
  }
  return Array.from(counts,([month,total])=>[month,Math.round(total*1000)/1000]);
}
