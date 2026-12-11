"use strict";

function v2Section(title, host = find("#v2-content")) {
  const section = text("section",null,"v2-section");
  section.append(text("h2",title));
  host.append(section);
  return section;
}

function v2Filter(section, specs, defaults, load) {
  const form = text("form",null,"v2-form");
  form.append(...specs.map(spec => field(spec,defaults)),text("button","查询","button"));
  section.append(form);
  submit(form,() => load(1));
  return form;
}

function v2Page(host, rows, headings, render, number, load) {
  const grid = text("div");
  table(grid,headings,rows.slice(0,50).map(render));
  const prev = action("上一页",() => load(number-1));
  const next = action("下一页",() => load(number+1));
  prev.disabled = number <= 1;
  next.disabled = rows.length <= 50;
  host.replaceChildren(grid,buttons(prev,text("span","第 "+number+" 页"),next));
}

const dueLabel = {UPCOMING:"即将到期",DUE:"今日到期",OVERDUE:"逾期",PLANNED:"计划中",
  NORMAL:"正常",NEAR:"临期",EXPIRED:"已过期"};
