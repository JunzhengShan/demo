"use strict";

const operations = "/api/admin/operations";
const reportNames = {rescue:"救助统计",adoption:"领养转化",consumption:"物资消耗",donation:"捐赠汇总",volunteer:"志愿者工时"};

async function operationsCards(host) {
  const value = await api(operations+"/overview");
  const fields = [
    ["在救动物",value.in_care],["累计救助",value.rescued],["累计领养动物",value.adopted],
    ["领养转化率",value.rate == null ? "—" : value.rate+"%"],["本月新增救助",value.monthly],
    ["启用物资品种",value.materials],["低库存品种",value.low_stock],
    ["志愿服务累计",Math.floor(value.service_minutes/60)+" 小时 "+value.service_minutes%60+" 分钟"],
    ["实际到账善款",Number(value.funds).toFixed(2)+" 元"]
  ];
  const section = v2Section("运营指标",host);
  const grid = text("div",null,"v2-grid");
  for (const [label,amount] of fields) {
    const card = text("div",null,"queue-card");
    card.append(text("span",label),text("strong",amount,"v2-metric"));
    grid.append(card);
  }
  section.append(grid);
  if (page==="admin") section.append(link("查看趋势与下载报表","/operations.html","button secondary"));
  return value;
}

async function operationsPage() {
  const value = await operationsCards(find("#v2-content"));
  const trend = v2Section("运营趋势");
  const charts = text("div",null,"v2-grid v2-trends");
  function bars(host, label, rows, suffix = "") {
    const box = text("section",null,"v2-section");
    box.append(text("h3",label));
    const max = suffix==="%" ? 100 : Math.max(1,...rows.map(([,amount]) => amount ?? 0));
    const chart = text("div",null,"v2-bars");
    chart.setAttribute("role","list");
    chart.setAttribute("aria-label",label);
    for (const [name,amount] of rows) {
      const row = text("div",null,"v2-bar-column");
      row.setAttribute("role","listitem");
      row.setAttribute("aria-label",name+"："+(amount==null ? "无数据" : amount+suffix));
      const track=text("div",null,"v2-bar-track"), fill=text("div",null,"v2-bar-fill");
      fill.style.height=(Math.max(0,Number(amount)||0)/max*100)+"%";
      fill.setAttribute("aria-hidden","true"); track.append(fill);
      row.append(text("strong",amount==null ? "—" : amount+suffix),track,text("span",name));
      chart.append(row);
    }
    box.append(chart);
    if (!rows.length) box.append(text("p","所选期间暂无记录。"));
    host.append(box);
  }
  function months(rows,field) {
    const counts = new Map();
    for (const row of rows) {
      const month = String(row.day).slice(0,7);
      counts.set(month,(counts.get(month) ?? 0)+Number(row[field] ?? 0));
    }
    return Array.from(counts,([month,amount]) => [month,Math.round(amount*1000)/1000]);
  }
  const now = new Date();
  const today = new Intl.DateTimeFormat("sv-SE",{timeZone:"Asia/Shanghai",year:"numeric",month:"2-digit",day:"2-digit"}).format(now);
  const previous = new Date(today+"T12:00:00Z");
  previous.setUTCDate(1);
  previous.setUTCMonth(previous.getUTCMonth()-5);
  const dateSpec = [{name:"from",label:"开始日期",type:"date",required:true},{name:"through",label:"结束日期",type:"date",required:true}];
  const trendFilter = v2Filter(trend,dateSpec,{from:previous.toISOString().slice(0,10),through:today},loadTrends);
  trend.append(text("p","按北京时间统计；空白月份显示为0，转化率无救助样本时显示 —。当前动物状态和库存预警不受趋势日期筛选影响。","v2-muted"));
  const trendLoader=v2Loader(charts);
  function quickDates(form,load) {
    const controls=buttons();
    for (const [label,count] of [["本月",1],["近三个月",3],["近半年",6]]) controls.append(action(label,() => {
      const start=new Date(v2Today()+"T12:00:00Z"); start.setUTCDate(1); start.setUTCMonth(start.getUTCMonth()-count+1);
      form.elements.namedItem("from").value=start.toISOString().slice(0,10);
      form.elements.namedItem("through").value=v2Today();
      return load();
    }));
    form.after(controls);
  }
  quickDates(trendFilter,loadTrends);
  trend.append(charts);
  async function loadTrends() {
    const dates=Object.fromEntries(new FormData(trendFilter));
    const query = param(dates);
    const monthly=(rows,field) => v2Months(rows,field,dates.from,dates.through);
    return trendLoader(() => Promise.all([
      api(operations+"/reports/rescue?"+query),api(operations+"/adoption-trend?"+query),
      api(operations+"/reports/adoption?"+query),api(operations+"/reports/consumption?"+query),
      api(operations+"/reports/donation?"+query),api(operations+"/reports/volunteer?"+query)
    ]),([rescue,adoption,conversion,stock,donation,volunteer]) => {
    charts.replaceChildren();
    bars(charts,"救助趋势",monthly(rescue.rows,"quantity"));
    bars(charts,"当前动物生命周期",[
      ["救助救治中",value.treating],["待领养",value.available],["已领养",value.adopted_state],["离世",value.deceased]
    ]);
    bars(charts,"首次领养趋势",monthly(adoption,"first_adoptions"));
    const cohort = new Map(monthly(conversion.rows,"adopted"));
    bars(charts,"救助批次领养转化率",monthly(conversion.rows,"rescued").map(([month,quantity]) =>
      [month,quantity ? Math.round((cohort.get(month) ?? 0)*10000/quantity)/100 : null]),"%");
    let consumed = new Map();
    for (const row of stock.rows) {
      const key = row.dimension+"（"+row.unit+"）";
      consumed.set(key,(consumed.get(key) ?? 0)+Number(row.quantity));
    }
    consumed = Array.from(consumed,([key,amount]) => [key,Math.round(amount*1000)/1000]).slice(0,12);
    const stockBox = text("section",null,"v2-section");
    stockBox.append(text("h3","物资消耗与库存预警"),
      link("当前低库存 "+value.low_stock+" 个品种","/stock-admin.html","button secondary"));
    if (!consumed.length) stockBox.append(text("p","所选期间暂无正常领用。"));
    for (const [name,amount] of consumed) stockBox.append(text("p",name+" · "+amount));
    charts.append(stockBox);
    bars(charts,"实际到账捐赠金额",months(donation.rows.filter(row => row.amount != null),"amount")," 元");
    bars(charts,"志愿服务工时",monthly(volunteer.rows,"quantity")," 分钟");
    });
  }

  const reports = v2Section("五类统计报表");
  const filters = v2Filter(reports,[
    {name:"report",label:"报表",options:Object.entries(reportNames)},...dateSpec,
    {name:"dimension",label:"动物种类",options:[["","全部"]]},
    {name:"material",label:"物资",lookup:v2MaterialChoices},
    {name:"role",label:"岗位名称"}
  ],{from:today.slice(0,7)+"-01",through:today},loadReport);
  const result = text("div");
  const reportLoader=v2Loader(result);
  reports.append(result);
  reports.append(text("p","领养转化按所选救助日期内的动物计算，截至结束日曾领养的动物按ID去重；退养仍保留成功历史。","v2-muted"));
  quickDates(filters,loadReport);
  const reportType = find("select[name=report]",filters);
  const dimension = find("select[name=dimension]",filters);
  const material = find("select[name=material]",filters);
  const role = find("input[name=role]",filters);
  let dimensionRequest=0;
  async function dimensions() {
    const version=++dimensionRequest;
    const kind = reportType.value;
    dimension.parentElement.hidden = kind === "volunteer";
    dimension.parentElement.firstChild.textContent = {consumption:"物资分类",donation:"捐赠类型"}[kind] ?? "动物种类";
    dimension.replaceChildren(Object.assign(text("option","全部"),{value:""}));
    material.parentElement.hidden = kind !== "consumption";
    material.value = "";
    role.parentElement.hidden = kind !== "volunteer";
    role.value = "";
    dimension.disabled=true;
    try {
      const choices=kind==="volunteer" ? [] : kind==="donation" ? [{id:1,label:"善款"},{id:2,label:"物资"}]
        : await api(kind==="consumption" ? "/api/inventory/dictionaries/MATERIAL_CATEGORY" : "/api/public/animals/species");
      if (version!==dimensionRequest) return;
      for (const row of choices) dimension.append(Object.assign(text("option",row.label),{value:row.id}));
    } catch (error) { if (version===dimensionRequest) message("筛选选项加载失败，可先查询全部数据："+error.message,true); }
    finally { if (version===dimensionRequest) dimension.disabled=false; }
  }
  reportType.addEventListener("change",() => { void dimensions(); void reportLoader(async()=>null,()=>result.replaceChildren(text("p","请查询所选报表。","v2-muted"))); });
  filters.addEventListener("reset-filters",()=>{void dimensions();});
  await dimensions();
  async function loadReport() {
    const {report,...values} = Object.fromEntries(new FormData(filters));
    const query = param(values);
    const base = operations+"/reports/"+report;
    return reportLoader(() => api(base+"?"+query),({title,from,through,columns,rows}) => {
    const footer = text("div");
    result.replaceChildren(text("h3",title+" · "+from+" 至 "+through),
      text("p","共 "+rows.length+" 行。导出包含全部查询结果，适用于汇总公示。"),
      link("下载 Excel",base+"/xlsx?"+query,"button secondary"),footer);
    function show(number) {
      const start = (number-1)*50;
      v2Page(footer,rows.slice(start,start+51),columns.map(column => column.label),
        row => columns.map(column => row[column.key]),number,show);
    }
    show(1);
    });
  }
  await Promise.all([loadTrends(),loadReport()]);
}

if (page === "operations") {
  navigation().then(operationsPage).catch(error => message(error.message,true));
}
