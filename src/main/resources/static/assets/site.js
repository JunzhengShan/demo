"use strict";

const page = document.body.dataset.page;
const find = (selector, root = document) => root.querySelector(selector);
const text = (tag, content, className) => {
  const node = document.createElement(tag);
  if (content !== undefined && content !== null) node.textContent = String(content);
  if (className) node.className = className;
  return node;
};
const link = (label, href, style) => {
  const node = text("a", label, style);
  node.href = href;
  return node;
};
function message(value, error = false) {
  const node = find("#message");
  node.textContent = value;
  node.classList.toggle("error", error);
  node.hidden = !value;
}
async function api(path, method = "GET", data) {
  const headers = { Accept: "application/json" };
  if (method !== "GET") {
    const csrf = await api("/api/auth/csrf");
    headers[csrf.header] = csrf.token;
  }
  const multipart = data instanceof FormData;
  if (data !== undefined && !multipart) headers["Content-Type"] = "application/json";
  const response = await fetch(path, {
    method, credentials: "same-origin", cache: "no-store", headers,
    body: data === undefined || multipart ? data : JSON.stringify(data)
  });
  const body = await response.json().catch(() => null);
  if (!response.ok || !body || body.code !== "OK") {
    throw new Error(body?.message || "无法完成请求，请重试");
  }
  return body.data;
}
function action(label, work, style = "button secondary small") {
  const button = text("button", label, style);
  button.type = "button";
  button.addEventListener("click", async () => {
    button.disabled = true;
    message("");
    try { await work(); } catch (error) { message(error.message, true); }
    finally { button.disabled = false; }
  });
  return button;
}
function submit(form, work, showError = err => message(err.message, true)) {
  form.addEventListener("submit", async event => {
    event.preventDefault();
    if (form.getAttribute("aria-busy")==="true") return;
    const button = find("button:not([type=button])", form);
    form.setAttribute("aria-busy","true");
    const caption=button.textContent;
    button.disabled = true;
    button.textContent="处理中…";
    message("");
    try { await work(Object.fromEntries(new FormData(form))); }
    catch (error) { showError(error); }
    finally { form.removeAttribute("aria-busy"); button.disabled=false; button.textContent=caption; }
  });
}
function date(value) {
  return value ? String(value).replace("T", " ").slice(0, 16) : "—";
}
function param(values) {
  const set = Object.entries(values).filter(([, value]) => value !== "" && value !== null && value !== undefined);
  return new URLSearchParams(set).toString();
}
function paging(host, data, load) {
  const pageCount = Math.max(1, Math.ceil(data.total / data.size));
  const prev = action("上一页", () => load(data.page - 1));
  const next = action("下一页", () => load(data.page + 1));
  prev.disabled = data.page <= 1;
  next.disabled = data.page >= pageCount;
  host.className = "pager";
  host.replaceChildren(text("span", "共 " + data.total + " 条 · " + data.page + "/" + pageCount), prev, next);
}
function noticeCards(host, data) {
  host.replaceChildren();
  if (!data.items.length) host.append(text("p", "目前没有可查看的公告。", "empty"));
  for (const notice of data.items) {
    const card = link("", "/notice.html?id=" + encodeURIComponent(notice.id), "notice-card");
    card.append(text("span", date(notice.publishedAt), "card-date"), text("h3", notice.title),
      text("p", notice.content.slice(0, 72) + (notice.content.length > 72 ? "…" : "")));
    host.append(card);
  }
}

async function navigation() {
  const session = await api("/api/auth/session");
  const nav = find("#site-nav");
  const animals = link("待领养动物","/animals.html");
  if (page === "animals" || page === "animal") animals.setAttribute("aria-current","page");
  nav.append(animals,link("爱心捐赠","/donation.html"));
  if (page === "index" || page === "notices" || page === "notice") {
    nav.children[page === "index" ? 0 : 1].setAttribute("aria-current", "page");
  }
  if (!session.authenticated) {
    nav.append(link("登录", "/login.html"), link("注册账号", "/register.html", "button"));
    return session;
  }
  const mine=navigationGroup(nav,"我的服务");
  const work=navigationGroup(nav,"站内业务");
  if (session.permissions.includes("account:self")) mine.append(link("个人中心", "/profile.html"));
  if (session.permissions.includes("volunteer:apply") || session.roles.includes("VOLUNTEER")) {
    const apply = link("志愿者申请", "/volunteer-application.html");
    if (page === "volunteer-application") apply.setAttribute("aria-current","page");
    mine.append(apply);
  }
  if (session.roles.includes("VOLUNTEER")) nav.append(link("志愿者工作台", "/volunteer.html"));
  if (session.roles.includes("ADMIN")) nav.append(link("管理后台", "/admin.html"));
  if (session.permissions.some(permission => permission.startsWith("animal:"))) {
    work.append(link("动物档案工作台","/animal-work.html"));
  }
  if (session.permissions.includes("donation:own:read")) mine.append(link("我的捐赠","/my-donations.html"));
  if (session.permissions.includes("donation:admin:read") && session.roles.includes("ADMIN")) work.append(link("捐赠管理","/donation-admin.html"));
  if (session.permissions.includes("donation:inbound:create") && session.permissions.includes("inventory:inbound:apply")) work.append(link("捐赠物资入库交接","/donation-staff.html"));
  if (session.permissions.includes("adoption:own:read")) mine.append(link("我的领养","/adoption.html"));
  if (session.permissions.some(permission=>["adoption:home-visit:execute","adoption:followup:execute"].includes(permission))) {
    work.append(link("家访与回访","/adoption-tasks.html"));
  }
  if (session.roles.includes("ADMIN") && session.permissions.includes("adoption:case:read")) {
    work.append(link("领养管理","/adoption-admin.html"));
  }
  if (session.permissions.includes("inventory:read") && session.roles.some(role => ["ADMIN","VOLUNTEER"].includes(role))) {
    const stock = link("物资库存", "/inventory.html");
    if (page === "inventory") stock.setAttribute("aria-current", "page");
    work.append(stock);
  }
  if (session.roles.includes("ADMIN")) work.append(link("志愿服务排班","/service-admin.html"));
  if (session.roles.includes("VOLUNTEER")) work.append(link("志愿服务与工时","/service.html"));
  if (session.roles.includes("ADMIN")) work.append(link("库存预警与盘点","/stock-admin.html"),link("业务到期提醒","/reminders.html"),link("统计报表","/operations.html"));
  if (session.roles.includes("ADMIN") && session.permissions.includes("system:backup:manage")) work.append(link("数据库备份","/backups.html"));
  mine.parentElement.hidden=!mine.children.length;
  work.parentElement.hidden=!work.children.length;
  const sidebar=find(".console-sidebar");
  if (sidebar && ["animal-work","adoption-admin","adoption-tasks","inventory"].includes(page)) {
    const admin=session.roles.includes("ADMIN");
    sidebar.append(link(admin ? "管理工作台" : "志愿者工作台",admin ? "/admin.html" : "/volunteer.html","section-back"));
  }
  nav.append(action("退出", async () => { await api("/api/auth/logout", "POST"); location.assign("/"); }));
  return session;
}
function navigationGroup(nav,title) {
  const group=text("details",null,"nav-menu");
  const items=text("div",null,"nav-menu-links");
  group.append(text("summary",title),items);
  group.addEventListener("keydown",event=>{
    if (event.key==="Escape") { group.open=false; find("summary",group).focus(); }
  });
  nav.append(group);
  return items;
}
const routeOptions=()=>new URLSearchParams(location.search);
const selectedOption=(name,allowed)=>{
  const value=routeOptions().get(name);
  return allowed.includes(value) ? value : "";
};
const loadingText=()=>text("p","正在加载…","loading");
async function publicPages(session) {
  if (page === "index" || page === "notices") {
    let q = "";
    const load = async (number = 1) => {
      const data = await api("/api/public/notices?" + param({ q, page:number, size:page === "index" ? 3 : 9 }));
      noticeCards(find("#notices"), data);
      if (page === "notices") paging(find("#notice-pager"), data, load);
    };
    await load();
    if (page === "notices") submit(find("#search-notices"), data => { q = data.q.trim(); return load(); });
  }
  if (page === "notice") {
    const id = new URLSearchParams(location.search).get("id");
    if (!id || !/^\d+$/.test(id)) throw new Error("公告编号无效");
    const notice = await api("/api/public/notices/" + id);
    find("#notice-detail").append(text("p", date(notice.publishedAt), "card-date"), text("h1", notice.title),
      text("p", notice.content, "notice-body"));
  }
  if (page === "login") submit(find("#login"), async data => {
    await api("/api/auth/login", "POST", data);
    const auth = await api("/api/auth/session");
    const next = new URLSearchParams(location.search).get("next");
    if (next && /^\/adoption\.html\?animal=[0-9]+$/.test(next) && auth.permissions.includes("adoption:apply")) {
      location.assign(next);
      return;
    }
    location.assign(auth.roles.includes("ADMIN") ? "/admin.html" : auth.permissions.includes("account:self") ? "/profile.html" : "/");
  });
  if (page === "register") submit(find("#register"), async data => {
    await api("/api/auth/register", "POST", data);
    location.assign("/login.html");
  });
  if (page === "profile") {
    const account = await api("/api/me");
    if (session.permissions.includes("donation:own:read")) {
      find("#my-donation-shortcut").append(link("我的捐赠", "/my-donations.html","button secondary"));
    }
    const form = find("#profile");
    find("#session-label").textContent = account.username + " · " + session.roles.join(" / ");
    for (const name of ["nickname", "phone", "email"]) form.elements[name].value = account[name] ?? "";
    submit(form, async data => { await api("/api/me", "PATCH", data); message("资料已保存"); });
    submit(find("#password"), async data => { await api("/api/me/password", "PUT", data); location.assign("/login.html"); });
    if (!session.permissions.includes("account:identity:bind")) find('a[href="/identity.html"]').hidden = true;
  }
  if (page === "identity") {
    const form = find("#identity");
    const result = find("#identity-result");
    const show = state => {
      form.hidden = state.bound;
      result.replaceChildren(text("p", state.bound
        ? "已绑定 · " + state.maskedName + " · " + state.maskedIdNumber : "当前账号尚未登记实名信息。"));
      if (state.bound) result.append(text("p", "登记时间 " + date(state.boundAt)));
    };
    show(await api("/api/me/identity"));
    submit(form, async data => {
      show(await api("/api/me/identity", "POST", data));
      form.reset();
      message("实名信息已登记");
    });
  }
  if (page === "volunteer-application") await volunteerApplicationPage();
  if (page === "volunteer") await volunteerWorkspace(session);
}

function field(spec, values) {
  const node=text("label");
  const caption=text("span",spec.label);
  if (spec.required) {
    const marker=text("span"," *","required-mark");
    marker.setAttribute("aria-hidden","true");
    caption.append(marker);
  }
  node.append(caption);
  const input = text(spec.options ? "select" : spec.multiline ? "textarea" : "input");
  input.name = spec.name;
  if (spec.options) {
    for (const [value, title] of spec.options) {
      const option = text("option", title);
      option.value = value;
      input.append(option);
    }
  } else if (!spec.multiline) input.type = spec.type || "text";
  else input.rows = 7;
  input.required = Boolean(spec.required);
  if (spec.max) input.maxLength = spec.max;
  if (spec.type === "number") { input.min=spec.min ?? 0; input.max=spec.max ?? 999999999; }
  if (spec.hint) input.placeholder=spec.hint;
  if (spec.type === "password") { input.minLength = 10; input.autocomplete = "new-password"; }
  if (values[spec.name] !== undefined && values[spec.name] !== null) input.value = values[spec.name];
  node.append(input);
  return node;
}
function table(host, headings, rows) {
  host.replaceChildren();
  if (!rows.length) { host.append(text("p", "没有符合条件的记录。", "empty")); return; }
  const scroll = text("div", null, "data-scroll");
  scroll.tabIndex=0;
  scroll.setAttribute("role","region");
  scroll.setAttribute("aria-label","数据表，可横向滚动");
  const table = text("table");
  const head = text("thead");
  const headingsRow = text("tr");
  headings.forEach(heading => { const th = text("th", heading); th.scope = "col"; headingsRow.append(th); });
  head.append(headingsRow);
  const tbody = text("tbody");
  for (const cells of rows) {
    const row = text("tr");
    for (const cell of cells) {
      const td = text("td");
      if (cell instanceof Node) td.append(cell);
      else td.textContent = cell ?? "—";
      row.append(td);
    }
    tbody.append(row);
  }
  table.append(head, tbody);
  scroll.append(table);
  host.append(scroll);
}
function buttons(...elements) {
  const host = text("div", null, "actions");
  host.append(...elements);
  return host;
}
const status = value => {
  const label=String(value ?? "—");
  const palette=/驳回|终止|取消|过期|禁用|离世|失败/.test(label) ? "negative"
    : /待|审核中|补充/.test(label) ? "pending" : "positive";
  return text("span",label,"tag "+palette);
};
const enabled = [[1,"启用"],[0,"禁用"]];
const roles = [["ADOPTER","领养申请人"],["DONOR","捐赠人"],["ADMIN","管理员"]];
const regFields = [
  {name:"username",label:"用户名",required:true,max:50}, {name:"nickname",label:"昵称",required:true,max:50},
  {name:"password",label:"初始密码（至少 10 个字符）",type:"password",required:true,max:72}
];
const dictionaryStatus = {name:"status",label:"状态",options:enabled,required:true};
function editor(title, specs, values, save) {
  const dialog = text("dialog", null, "panel");
  const heading = text("h2", title);
  heading.id = "editor-title";
  dialog.setAttribute("aria-labelledby", heading.id);
  const form = text("form");
  const error = text("p", null, "message error");
  error.role = "alert";
  error.hidden = true;
  const saveButton = text("button", "保存", "button");
  form.append(...specs.map(spec => field(spec, values)),
    error, buttons(saveButton, action("取消", () => dialog.close(), "button secondary")));
  dialog.append(heading, form);
  dialog.addEventListener("close", () => dialog.remove());
  submit(form, async input => {
    error.hidden = true;
    for (const spec of specs) {
      if (spec.type === "number" || spec.name === "status") {
        input[spec.name] = input[spec.name] === "" ? null : Number(input[spec.name]);
      }
    }
    await save(input);
    dialog.close();
  }, err => { error.textContent = err.message; error.hidden = false; });
  document.body.append(dialog);
  dialog.showModal();
  return dialog;
}
function panel(host, title) {
  const section = text("section", null, "panel");
  if (title) section.append(text("h2", title));
  host.append(section);
  return section;
}
function records(host, url, columns, render, specs = [], initial = {}) {
  const rows = text("div");
  const pager = text("div");
  const params = { ...initial };
  let request=0;
  const load=async (num=1)=>{
    const revision=++request;
    rows.setAttribute("aria-busy","true");
    if (!rows.hasChildNodes()) rows.append(loadingText());
    try {
      const data=await api(url+"?"+param({...params,page:num,size:8}));
      if (revision!==request) return;
      table(rows,columns,data.items.map(render));
      paging(pager,data,load);
    } catch (error) {
      if (revision!==request) return;
      if (rows.querySelector(".loading")) rows.replaceChildren(text("p","记录暂时无法加载。","empty"));
      throw error;
    } finally {
      if (revision===request) rows.removeAttribute("aria-busy");
    }
  };
  if (specs.length) {
    const form = text("form", null, "horizontal");
    form.append(...specs.map(spec => field(spec, params)), text("button", "筛选", "button secondary"));
    submit(form, data => { Object.assign(params, data); return load(); });
    host.append(form);
  }
  host.append(rows, pager);
  load().catch(error => message(error.message, true));
  return load;
}

const applicationStatus = ["待审核", "审核通过", "已驳回"];
const eligibilityStatus = { ACTIVE:"资格有效", REVOKED:"资格已取消", PENDING:"申请待审核", UNQUALIFIED:"尚未获得资格" };
const myVolunteerApi = "/api/me/volunteer";
const adminVolunteerApi = "/api/admin/volunteer";

function details(host, entries) {
  const list = text("dl", null, "record-fields");
  for (const [label,value] of entries) list.append(text("dt",label),text("dd",value ?? "—"));
  host.append(list);
}

function applicationDetails(host, application) {
  details(host, [
    ["申请编号",application.applicationNo], ["申请人",application.nickname],
    ["提交时间",date(application.createdAt)], ["审核状态",applicationStatus[application.status]],
    ["申请原因",application.reason], ["志愿服务经验",application.experience],
    ["审核人",application.reviewerName], ["审核时间",date(application.reviewedAt)],
    [application.status === 2 ? "驳回原因" : "审核意见",application.reviewComment]
  ]);
}

function profileDetails(host, profile, showStatus = true) {
  const entries = [["志愿者编号",profile.volunteerNo], ["昵称",profile.nickname], ["账号",profile.username]];
  if (showStatus) entries.push(["当前资格",profile.status === 1 ? "资格有效" : "资格已取消"]);
  entries.push(["首次加入",date(profile.joinedAt)]);
  if (profile.status === 0) entries.push(["取消时间",date(profile.revokedAt)], ["取消原因",profile.revokeReason]);
  details(host,entries);
}

function myVolunteerApplications() {
  return records(find("#my-volunteer-applications"), myVolunteerApi + "/applications",
    ["申请编号","提交时间","状态","审核结果","操作"], row => [
      row.applicationNo,date(row.createdAt),status(applicationStatus[row.status]),row.reviewComment,
      action("查看详情", async () => {
        const application = await api(myVolunteerApi + "/applications/" + row.id);
        const host = find("#my-application-detail");
        host.className = "subsection";
        host.replaceChildren();
        const box = panel(host,"申请详情");
        applicationDetails(box,application);
        box.scrollIntoView({block:"nearest"});
      })
    ]);
}

function revocationRecords(host, url) {
  return records(host,url,["申请编号","取消时间","操作人员","取消原因"],row =>
    [row.applicationNo,date(row.revokedAt),row.operatorName ?? "历史记录",row.reason]);
}

async function volunteerApplicationPage() {
  const form = find("#volunteer-application-form");
  const loadApplications = myVolunteerApplications();
  const history = find("#my-revocation-panel");
  const label = find("#eligibility-note");
  const qualification = find("#qualification-card");

  async function showQualification() {
    const value = await api(myVolunteerApi + "/qualification");
    qualification.replaceChildren(text("h2","当前资格"),status(eligibilityStatus[value.state]));
    if (value.profile) {
      profileDetails(qualification,value.profile,false);
      if (history.hidden) {
        history.hidden = false;
        revocationRecords(find("#my-revocations"),myVolunteerApi + "/revocations");
      }
    }
    form.hidden = !value.canApply;
    label.replaceChildren();
    if (!value.identityBound) {
      label.append(text("span","提交志愿者申请前，请先完成"),link("实名绑定","/identity.html"),text("span","。"));
    } else if (value.state === "PENDING") label.textContent = "已提交申请，可在下方查看审核进度。";
    else if (value.state === "ACTIVE") label.append(link("打开志愿者工作台 →","/volunteer.html","text-link"));
    else if (value.state === "REVOKED") label.textContent = "资格已取消。重新提交申请，经审核通过后恢复。";
    else if (value.latestApplicationStatus === 2) label.textContent = "上一份申请已驳回。查看审核意见后可重新申请。";
    else label.textContent = "已完成实名登记，可以提交申请。";
    find("#submit-volunteer").textContent = value.profile || value.latestApplicationStatus === 2 ? "重新申请" : "提交申请";
  }

  await showQualification();
  submit(form,async payload => {
    await api(myVolunteerApi + "/applications","POST",payload);
    form.reset();
    await showQualification();
    await loadApplications();
    message("申请已提交");
  });
}

async function volunteerWorkspace(session) {
  const data = await api("/api/volunteer/entry");
  find("#volunteer-session").textContent = data.username + " · 志愿资格有效";
  const profile = find("#volunteer-profile");
  if (session.permissions.includes("volunteer:record:own")) {
    profileDetails(profile,await api("/api/volunteer/profile"));
  } else {
    profile.append(text("p","当前角色未配置档案查看权限。"));
  }
  myVolunteerApplications();
  volunteerQuickLinks(session,find("#volunteer-quick"));
  await workQueue(find("#volunteer-queue"),"volunteer");
}

async function administrator(session) {
  const root = find("#console-main");
  const nav = find("#admin-nav");
  const can = value => session.permissions.includes("system:" + value);
  const sections = [
    ["home","管理工作台",null,workbench], ["users","用户账号","user:manage",users],
    ["roles","角色与权限","role:manage",rolePage], ["dictionary","基础字典","dict:manage",dictionary],
    ["announcements","公告管理","notice:manage",announcements], ["logs","操作日志","log:read",logs],
    ["volunteer-review","志愿资格审核","volunteer:review",volunteerReviews],
    ["volunteer-profiles","志愿者档案","volunteer:profile:manage",volunteerProfiles]
  ].filter(section => !section[2] || (section[2].startsWith("volunteer:")
    ? session.permissions.includes(section[2]) : can(section[2])));

  async function open(key) {
    const section = sections.find(row => row[0] === key) || sections[0];
    for (const button of nav.querySelectorAll("[data-key]")) {
      if (button.dataset.key === section[0]) button.setAttribute("aria-current","page");
      else button.removeAttribute("aria-current");
    }
    const header = text("header", null, "page-heading");
    header.append(text("p", "社区救助站后台", "eyebrow"), text("h1", section[1]));
    const body = text("div");
    root.replaceChildren(header, body);
    await section[3](body);
  }

  const addGroup=(title,items)=>{
    if (!items.length) return;
    const group=text("div",null,"side-group");
    if (title) group.append(text("p",title,"side-label"));
    group.append(...items);
    nav.append(group);
  };
  const sectionsIn=keys=>sections.filter(([key])=>keys.includes(key)).map(([key,title])=>{
    const button = action(title, () => open(key), "");
    button.dataset.key = key;
    return button;
  });
  addGroup("",sectionsIn(["home"]));
  const modules=[
    ["donation:admin:read","捐赠管理","/donation-admin.html"],
    ["animal:internal:read","动物档案与审核","/animal-work.html"],
    ["adoption:case:read","领养与家访回访","/adoption-admin.html"],
    ["inventory:read","物资与库存","/inventory.html"]
  ];
  addGroup("业务模块",modules.filter(([code])=>session.permissions.includes(code)).map(([,name,path])=>link(name,path)));
  addGroup("志愿者",sectionsIn(["volunteer-review","volunteer-profiles"]));
  addGroup("系统设置",sectionsIn(["users","roles","dictionary","announcements","logs"]));

  async function workbench(host) {
    const metrics=text("div");
    const queue=text("div");
    host.append(metrics,queue);
    await Promise.all([workQueue(queue,"admin"),operationsCards(metrics).catch(error=>metrics.append(text("p",error.message,"queue-error")))]);
  }

  function volunteerReviews(host) {
    const list = panel(host);
    const tabs = text("div",null,"actions filter-tabs");
    const body = text("div");
    const extra = text("div");
    extra.id = "volunteer-review-detail";
    list.append(tabs,body);
    host.append(extra);
    const path = adminVolunteerApi + "/applications";
    const modes = [
      ["待审核",{status:0},[]],
      ["审核历史",{reviewed:true},[["","全部结果"],[1,"审核通过"],[2,"已驳回"]]],
      ["全部申请",{},[["","全部状态"],[0,"待审核"],[1,"审核通过"],[2,"已驳回"]]]
    ];

    function selectTab(index) {
      const [,params,filters] = modes[index];
      Array.from(tabs.children).forEach((button,i) => button.setAttribute("aria-pressed",String(index === i)));
      body.replaceChildren();
      extra.replaceChildren();
      const specs = [{name:"q",label:"申请编号、账号或昵称"}];
      if (filters.length) specs.push({name:"status",label:"审核状态",options:filters});
      const load = records(body,path,["申请编号","申请人","提交时间","状态","操作"],row => [
        row.applicationNo,row.nickname,date(row.createdAt),status(applicationStatus[row.status]),
        action("查看详情",async () => {
          const application = await api(path + "/" + row.id);
          extra.replaceChildren();
          const detail = panel(extra,"志愿者申请详情");
          applicationDetails(detail,application);
          if (application.status === 0 && application.userId !== session.id) {
            const change = approve => editor(approve ? "审核通过" : "驳回志愿者申请",
              [{name:"comment",label:approve ? "审核意见（选填）" : "驳回原因",max:500,multiline:true,required:!approve}],
              {},async input => {
                const updated = await api(path + "/" + row.id + "/review","POST",{approved:approve,comment:input.comment});
                detail.replaceChildren(text("h2","志愿者申请详情"));
                applicationDetails(detail,updated);
                message(approve ? "审核通过，申请人重新登录后可使用志愿者入口" : "申请已驳回");
                await load();
              });
            detail.append(buttons(action("审核通过",()=>change(true),"button"),action("驳回",()=>change(false),"button secondary")));
          } else if (application.status === 0) detail.append(text("p","本人申请须由其他管理员审核。","callout"));
          detail.scrollIntoView({block:"nearest"});
        })
      ],specs,params);
    }
    modes.forEach(([caption],index) => tabs.append(action(caption,() => selectTab(index))));
    selectTab(0);
  }

  function volunteerProfiles(host) {
    const list = panel(host);
    const extra = text("div");
    extra.id = "volunteer-profile-detail";
    const path = adminVolunteerApi + "/profiles";
    const load = records(list,path,["志愿者编号","账号","昵称","资格","操作"],row => [
      row.volunteerNo,row.username,row.nickname,status(row.status === 1 ? "有效" : "已取消"),
      action("查看档案",async () => {
        const member = await api(path + "/" + row.id);
        extra.replaceChildren();
        const detail = panel(extra,"志愿者档案");
        function showProfile(value) {
          detail.replaceChildren(text("h2","志愿者档案"));
          profileDetails(detail,value);
          if (value.status === 1) detail.append(action("取消资格",() => editor("取消志愿者资格",
            [{name:"reason",label:"取消原因",required:true,max:500,multiline:true}],{},async input => {
              showProfile(await api(path + "/" + row.id + "/revoke","POST",input));
              message("志愿资格已取消");
              await load();
              await refreshRevocations();
            }),"button secondary"));
        }
        showProfile(member);
        const services=panel(extra,"志愿服务工时与评价");
        const entries=text("div");
        services.append(entries);
        async function serviceHistory(number=1) {
          const data=await api("/api/admin/service/volunteers/"+member.userId+"/history?page="+number);
          let totals=find(".service-totals",services);
          if (!totals) { totals=text("p",null,"service-totals"); services.prepend(totals); }
          totals.textContent="完成 "+data.totals.completed+" 项 · 有效工时 "+data.totals.minutes+" 分钟";
          v2Page(entries,data.items,["任务","日期","有效分钟","评价"],item=>
            [item.title,date(item.starts_at),item.minutes,item.evaluation],number,serviceHistory);
        }
        await serviceHistory();
        const history = panel(extra,"历史申请");
        records(history,path + "/" + row.id + "/applications",["申请编号","提交时间","状态","审核结果"],item =>
          [item.applicationNo,date(item.createdAt),status(applicationStatus[item.status]),item.reviewComment]);
        const revocations = panel(extra,"资格取消记录");
        const refreshRevocations = revocationRecords(revocations,path + "/" + row.id + "/revocations");
        detail.scrollIntoView({block:"nearest"});
      })
    ],[{name:"q",label:"志愿者编号、账号或昵称"},
       {name:"status",label:"资格状态",options:[["","全部"],[1,"有效"],[0,"已取消"]]}]);
    host.append(extra);
  }

  function users(host) {
    const box = panel(host);
    const extra = text("div");
    const load = records(box, "/api/admin/users", ["账号","昵称","状态","角色","操作"], row => {
      const options = [
        action("详情", async () => {
          const user = await api("/api/admin/users/" + row.id);
          extra.replaceChildren();
          const detail = panel(extra,"账号详情");
          detail.append(text("p", user.username + " · " + user.nickname),
            text("p", "电话 " + (user.phone ?? "—") + " · 邮箱 " + (user.email ?? "—")),
            text("p", "实名 " + (user.identityBound ? "已登记" : "未登记")));
          if (can("role:manage")) {
            const assigned = await api("/api/admin/users/" + row.id + "/roles");
            detail.append(text("p", "当前关联角色 " + assigned.map(r => r.roleCode).join(" / ")),
              action("变更角色", () => editor("变更角色 · " + row.username, [
                {name:"roleCode",label:"角色",options:roles},
                {name:"change",label:"操作",options:[["grant","授予"],["revoke","取消"]]}
              ], {}, async input => {
                const base = "/api/admin/users/" + row.id + "/roles";
                if (input.change === "grant") await api(base, "POST", {roleCode:input.roleCode});
                else await api(base + "/" + input.roleCode, "DELETE");
                message("角色已变更");
                extra.replaceChildren();
                await load();
              })));
          }
          detail.scrollIntoView({block:"nearest"});
        }),
        action(row.status === 1 ? "禁用" : "启用", () => editor("更新账号状态 · " + row.username,
          [dictionaryStatus], {status:row.status === 1 ? 0 : 1}, async input => {
            await api("/api/admin/users/" + row.id + "/status", "PATCH", input);
            message("账号状态已更新"); await load();
          })),
        action("重置密码", () => editor("重置密码 · " + row.username,
          [{name:"newPassword",label:"新密码",type:"password",required:true,max:72}], {}, async input => {
            await api("/api/admin/users/" + row.id + "/password", "PUT", input);
            message("密码已重置，旧会话已失效");
          }))
      ];
      return [row.username, row.nickname, status(row.status === 1 ? "启用" : "禁用"),
        row.roles.map(role => role.roleCode).join(" / "), buttons(...options)];
    }, [{name:"q",label:"用户名或昵称"},{name:"status",label:"账号状态",options:[["","全部"],...enabled]}]);
    box.prepend(action("新增账号", () => editor("新增账号", regFields, {}, async input => {
      await api("/api/admin/users", "POST", input); message("账号已新增"); await load();
    }), "button"));
    host.append(extra);
  }

  async function rolePage(host) {
    const box = panel(host, "角色列表");
    const detail = panel(host, "权限配置");
    const [roleData, permissions] = await Promise.all([api("/api/admin/roles"), api("/api/admin/permissions")]);
    const rows = text("div");
    box.append(rows);
    async function configure(code) {
      const value = await api("/api/admin/roles/" + code + "/permissions");
      const form = text("form");
      const keys = text("div", null, "field-grid");
      const chosen = new Set(value.permissions);
      const allowed = new Set(value.editableScope);
      for (const permission of permissions) {
        const caption = text("span", permission.permissionName);
        caption.append(text("span", " " + permission.permissionCode, "permission-caption"));
        const label = text("label", null, "check");
        const control = text("input");
        control.type = "checkbox";
        control.name = permission.permissionCode;
        control.checked = chosen.has(permission.permissionCode);
        control.disabled = !allowed.has(permission.permissionCode) || permission.status !== 1;
        label.append(control, caption);
        keys.append(label);
      }
      form.append(keys);
      if (allowed.size) form.append(text("button", "保存权限", "button"));
      submit(form, async input => {
        await api("/api/admin/roles/" + code + "/permissions", "PUT", {permissions:Object.keys(input)});
        message("角色权限已保存");
      });
      detail.replaceChildren(text("h2", value.role.roleName + " · " + code), form);
    }
    table(rows, ["编码","名称","状态","权限"], roleData.map(role =>
      [role.roleCode,role.roleName,status(role.status === 1 ? "启用" : "禁用"),action("查看配置", () => configure(role.roleCode))]));
    if (roleData.length) await configure(roleData[0].roleCode);
  }

  function dictionary(host) {
    const path = "/api/admin/dictionary/types";
    const codes = {name:"code",label:"编码",required:true,max:50};
    const types = [{name:"name",label:"字典名称",required:true,max:100},
      {name:"description",label:"描述",max:255}, dictionaryStatus];
    const items = [{name:"label",label:"显示名称",required:true,max:100},
      {name:"sortOrder",label:"排序",type:"number",required:true}, dictionaryStatus];
    const typesBox = panel(host, "字典类型");
    const extra = text("div");
    const loadTypes = records(typesBox, path, ["编码","名称","状态","操作"], row => [
      row.dictCode,row.dictName,status(row.status === 1 ? "启用" : "禁用"),buttons(
        action("字典项", () => openItems(row)),
        action("编辑", () => editor("编辑字典 · " + row.dictCode, types, { ...row, name:row.dictName }, async input => {
          await api(path + "/" + row.id, "PUT", input); message("字典已保存"); await loadTypes();
        }))
      )
    ], [{name:"q",label:"编码或名称"}]);
    typesBox.prepend(action("新增类型", () => editor("新增字典类型", [codes,...types], {status:1}, async input => {
      await api(path, "POST", input); message("字典已新增"); await loadTypes();
    }), "button"));
    host.append(extra);

    function openItems(row) {
      extra.replaceChildren();
      const box = panel(extra,row.dictName + " · 字典项");
      const itemsPath = path + "/" + row.id + "/items";
      const loadItems = records(box, itemsPath, ["编码","名称","排序","状态","操作"], item => [
        item.itemCode,item.itemLabel,item.sortOrder,status(item.status === 1 ? "启用" : "禁用"),
        action("编辑", () => editor("编辑字典项 · " + item.itemCode, items, { ...item, label:item.itemLabel }, async input => {
          await api(itemsPath + "/" + item.id, "PUT", input); message("字典项已保存"); await loadItems();
        }))
      ]);
      const fixed = ["ANIMAL_STATUS","ANIMAL_GENDER","MEDICAL_TYPE","INBOUND_SOURCE"].includes(row.dictCode);
      if (!fixed) box.prepend(action("新增字典项", () => editor("新增字典项", [codes,...items], {sortOrder:10,status:1},
        async input => { await api(itemsPath,"POST",input); message("字典项已新增"); await loadItems(); }), "button"));
      else box.prepend(text("p", "核心字典的业务编码保持固定，可维护显示名称与排序。", "callout"));
      box.scrollIntoView({block:"nearest"});
    }
  }

  function announcements(host) {
    const path = "/api/admin/notices";
    const specs = [{name:"title",label:"标题",required:true,max:200},
      {name:"noticeType",label:"分类编码",required:true,max:50},
      {name:"content",label:"公告内容（纯文本）",multiline:true,required:true,max:10000}];
    const box = panel(host);
    const load = records(box, path, ["标题","分类","状态","更新时间","操作"], row => [
      row.title, row.noticeType, status(["草稿","已发布","已下架"][row.status] || "—"),date(row.updatedAt),
      buttons(action("编辑", () => editor("编辑公告", specs, row, async input => {
        await api(path + "/" + row.id, "PUT", input); message("公告已保存"); await load();
      })), action(row.status === 1 ? "下架" : "发布", () => editor(
        (row.status === 1 ? "下架" : "发布") + "公告 · " + row.title, [], {}, async () => {
          await api(path + "/" + row.id + (row.status === 1 ? "/withdraw" : "/publish"), "POST");
          message("公告状态已更新"); await load();
        })))
    ], [{name:"q",label:"搜索公告标题"}]);
    box.prepend(action("新增公告", () => editor("新增公告", specs, {noticeType:"GENERAL"}, async input => {
      await api(path, "POST", input); message("草稿已创建"); await load();
    }), "button"));
  }

  function logs(host) {
    const box = panel(host);
    records(box,"/api/admin/logs", ["时间","操作人员","模块","操作类型","对象","结果"], row => [
      date(row.operatedAt),row.operatorName ?? "未识别",row.moduleCode,row.operationType,
      row.businessType ? row.businessType + " #" + row.businessId : "—",status(row.result === 1 ? "成功" : "失败")
    ], [{name:"module",label:"模块编码"},{name:"result",label:"结果",options:[["","全部"],["1","成功"],["0","失败"]]}]);
  }
  await open(routeOptions().get("tab") || "home");
}

(async () => {
  if (["animals","animal","animal-work","adoption","adoption-admin","adoption-tasks","inventory","donation","my-donations",
       "donation-public","donation-staff","donation-admin","service-admin","service","stock-admin","reminders","operations","backups"].includes(page)) return;
  try {
    const session = await navigation();
    if (page === "admin") await administrator(session);
    else await publicPages(session);
  } catch (error) { message(error.message, true); }
})();
