"use strict";

const ani = "/api/staff/animals";
const pubAni = "/api/public/animals";
const archivePath = ani + "/archives";
const rescuePath = ani + "/rescues";
const medicalPath = ani + "/medical";
const carePath = ani + "/care";
const life = ["救助救治中","待领养","已领养","离世"];
const gender = ["未知","雄性","雌性"];
const medicalKinds = [["VACCINE","疫苗接种"],["DEWORMING","驱虫"],["STERILIZATION","绝育"],["TREATMENT","伤病治疗"]];
const medicalLabels = Object.fromEntries(medicalKinds);
const reviewFilters = [["","全部状态"],...[0,1,2].map(i=>[i,applicationStatus[i]])];
const trueFalse = [[false,"否"],[true,"是"]];
const genderOptions = gender.map((label,value)=>[value,label]);
const choiceOptions = items => items.map(item=>[item.id,item.label]);
const fileUrl = (id, publicly) => (publicly ? "/api/public/animal-photos/" : ani+"/photos/")+id;

function picture(id, label, publicly) {
  const photo = text("img");
  photo.src = fileUrl(id,publicly);
  photo.alt = label;
  photo.decoding="async";
  return photo;
}

async function publicAnimalsPage(session) {
  if (page === "animal") {
    const id = new URLSearchParams(location.search).get("id");
    if (!id || !/^\d+$/.test(id)) throw new Error("动物编号无效");
    const item = await api(pubAni+"/"+id);
    const photos = await api(pubAni+"/"+id+"/photos");
    const host = find("#public-animal");
    const layout = text("div",null,"animal-public-grid");
    const photosBox = panel(layout,"公开照片");
    if (photos.length) {
      const images = text("div",null,"animal-photo-grid");
      photos.forEach(photo => {
        const figure = text("figure");
        figure.append(picture(photo,item.animalName+"的公开照片",true));
        images.append(figure);
      });
      photosBox.append(images);
    } else photosBox.append(text("p","暂无公开照片","empty"));
    const summary = panel(layout);
    summary.append(status(item.occupied ? "领养申请审核中" : "待领养"),text("h1",item.animalName));
    details(summary,[["动物编号",item.animalNo],["种类",item.species],["品种",item.breed],["性别",gender[item.gender]],
      ["建档估计月龄",item.estimatedAgeMonths],["性格",item.personality]]);
    const apply = "/adoption.html?animal=" + item.id;
    if (item.occupied || (session.authenticated && !session.permissions.includes("adoption:apply"))) {
      const next = text("button","领养申请","button secondary");
      next.disabled = true;
      summary.append(next,text("p",item.occupied ? "已有有效申请，开放情况以动物状态为准。" : "当前账号未获得领养申请权限。"));
    } else {
      summary.append(link(session.authenticated ? "提交领养申请" : "登录后申请",session.authenticated ? apply :
        "/login.html?next="+encodeURIComponent(apply),"button"));
      summary.append(text("p","获准提交申请后，须依次完成资质初审、家访复核和协议登记。"));
    }
    host.replaceChildren(layout);
    return;
  }

  const filter = find("#animal-filters");
  const species = choiceOptions(await api(pubAni+"/species"));
  filter.append(field({name:"species",label:"动物种类",options:[["","全部种类"],...species]},{}),
    field({name:"gender",label:"性别",options:[["","全部性别"],...genderOptions]},{}),text("button","筛选","button"));
  let query = {};
  async function load(number=1) {
    const data = await api(pubAni+"?"+param({...query,page:number,size:9}));
    const results = find("#public-animals");
    results.replaceChildren();
    if (!data.items.length) results.append(text("p","目前没有符合筛选条件的待领养动物。","empty"));
    for (const item of data.items) {
      const card = link("","/animal.html?id="+item.id,"notice-card animal-card");
      const figure = text("figure");
      const caption = text("figcaption");
      caption.append(status(item.occupied ? "领养申请审核中" : "待领养"),text("h2",item.animalName),
        text("p",[item.species,item.breed,gender[item.gender]].filter(Boolean).join(" · ")));
      const cover=item.photoId ? picture(item.photoId,item.animalName+"的照片",true) : text("p","暂无公开照片","animal-cover-empty");
      if (item.photoId) cover.loading="lazy";
      figure.append(cover,caption);
      card.append(figure);
      results.append(card);
    }
    paging(find("#animal-pager"),data,load);
  }
  await load();
  submit(filter,input=>{ query=input; return load(); });
}

function inputValue(input, name) {
  const value=input[name];
  if (["speciesId","breedId","gender","estimatedAgeMonths","animalId","vaccineTypeId","previousId"].includes(name)) {
    return value === "" || value === undefined || value === null ? null : Number(value);
  }
  if (name === "abnormal") return value === "true";
  return value === "" || value === undefined ? null : value;
}

function requestData(input,specs) {
  return Object.fromEntries(specs.map(spec=>[spec.name,inputValue(input,spec.name)]));
}

function postFiles(path,data,selected) {
  const body=new FormData();
  if (data) body.append("data",new Blob([JSON.stringify(data)],{type:"application/json"}));
  for (const candidate of selected) body.append("files",candidate);
  return api(path,"POST",body);
}

function fileField(required,label) {
  const node=text("label",label);
  const input=text("input");
  input.type="file";
  input.name="files";
  input.accept="image/png,image/jpeg,.jpg,.jpeg,.png";
  input.multiple=true;
  input.required=required;
  node.append(input,text("small","PNG、JPEG，每张最多 5 MiB。"));
  return node;
}

function animalForm(host,id,specs,defaults,caption,attachment,send) {
  const form=text("form",null,"record-editor");
  form.id=id;
  const grid=text("div",null,"field-grid");
  for (const spec of specs) {
    const control=field(spec,defaults);
    if (spec.multiline) control.classList.add("wide");
    const input=find("input",control);
    if (input?.type==="number") {
      input.min=spec.min ?? 0;
      input.max=spec.max ?? 999999999;
    }
    grid.append(control);
  }
  form.append(grid);
  if (attachment) form.append(fileField(attachment.required,attachment.label));
  form.append(text("button",caption,"button"));
  host.append(form);
  submit(form,input=>send(requestData(input,specs),form.elements.files?.files ?? [],form));
  return form;
}

function gallery(host,photos,manage) {
  if (!photos.length) { host.append(text("p","暂无照片。","empty")); return; }
  const grid=text("div",null,"animal-photo-grid");
  for (const item of photos) {
    const frame=text("figure");
    const img=picture(item.id,"动物照片",false);
    const caption=text("figcaption",item.fileName);
    if (manage) caption.append(text("p",[item.cover ? "封面" : null,item.visible ? "公开" : "内部", "排序 "+item.sortOrder]
      .filter(Boolean).join(" · ")), manage(item));
    frame.append(img,caption);
    grid.append(frame);
  }
  host.append(grid);
}

async function animalWorkbench(session) {
  const nav=find("#animal-nav"), root=find("#animal-content");
  const has=permission=>session.permissions.includes("animal:"+permission);
  const admin=session.roles.includes("ADMIN");
  const manager=admin && has("archive:manage");
  const screens=[
    ["archives","站内动物档案",has("internal:read"),archivesScreen],
    ["rescue-form","救助建档申请",has("rescue:submit"),rescueForm],
    ["my-rescues","我的建档申请",has("rescue:submit"),host=>rescueEntries(host,true)],
    ["rescue-review","建档审核",admin && has("rescue:review"),host=>rescueEntries(host,false)],
    ["care-form","录入养护与异常",has("care:create"),careForm],
    ["care-list",manager ? "养护与异常记录" : "我的养护记录",manager || has("care:create"),careScreen],
    ["medical-form","医疗记录提交",has("medical:submit"),medicalForm],
    ["my-medical","我的医疗记录",has("medical:submit"),host=>medicalEntries(host,true)],
    ["medical-review","医疗审核",admin && has("medical:review"),host=>medicalEntries(host,false)]
  ].filter(screen=>screen[2]);
  if (!screens.length) throw new Error("当前账号未配置动物档案权限");
  const [species,breeds,vaccines]=await Promise.all(["ANIMAL_SPECIES","ANIMAL_BREED","VACCINE_TYPE"]
    .map(kind=>api(ani+"/dictionaries/"+kind).then(choiceOptions)));
  const detailSpecs=[
    {name:"animalName",label:"动物名称",required:true,max:50},
    {name:"speciesId",label:"动物种类",required:true,options:[["","请选择"],...species]},
    {name:"breedId",label:"动物品种",options:[["","未填写"],...breeds]},
    {name:"gender",label:"性别",options:genderOptions,required:true},
    {name:"estimatedAgeMonths",label:"预估月龄",type:"number",max:600},
    {name:"rescueTime",label:"救助时间",type:"datetime-local",required:true},
    {name:"rescueLocation",label:"救助地点",required:true,max:255},
    {name:"healthDescription",label:"初始健康情况",required:true,multiline:true,max:4000},
    {name:"personality",label:"性格描述",multiline:true,max:4000}
  ];
  const animalId={name:"animalId",label:"档案 ID（可从档案详情进入）",type:"number",min:1,required:true};
  const medicalSpecs=[animalId,{name:"medicalType",label:"医疗类别",options:medicalKinds,required:true},
    {name:"vaccineTypeId",label:"疫苗类型（仅疫苗接种）",options:[["","未填写"],...vaccines]},
    {name:"medicalTime",label:"医疗时间",type:"datetime-local",required:true},
    {name:"medicalTitle",label:"事项名称",required:true,max:100},
    {name:"hospitalName",label:"医疗机构",max:100},{name:"nextDueDate",label:"下次到期日期",type:"date"},
    {name:"medicalDescription",label:"治疗描述",multiline:true,required:true,max:4000},
    {name:"treatmentResult",label:"治疗结果",multiline:true,max:4000}];

  async function open(key, data={}) {
    const screen=screens.find(row=>row[0]===key) ?? screens[0];
    for (const button of nav.children) {
      if (button.dataset.key===screen[0]) button.setAttribute("aria-current","page");
      else button.removeAttribute("aria-current");
    }
    const heading=text("header",null,"page-heading");
    heading.append(text("p","动物档案工作台","eyebrow"),text("h1",screen[1]));
    const host=text("div");
    root.replaceChildren(heading,host);
    await screen[3](host,data);
    window.scrollTo(0,0);
  }
  for (const [key,label] of screens) {
    const item=action(label,()=>open(key),"");
    item.dataset.key=key;
    nav.append(item);
  }

  function rescueForm(host,source={}) {
    const box=panel(host,source.id ? "基于驳回申请重新提交" : "新建救助申请");
    if (source.id) box.append(text("p","原申请 "+source.applicationNo+"，请重新上传照片。","callout"));
    const defaults={...source,rescueTime:source.rescueTime?.slice(0,16)};
    animalForm(box,"rescue-form",detailSpecs,defaults,"提交建档申请",{required:true,label:"救助照片（1–6 张）"},
      async (input,images)=>{
        const result=await postFiles(rescuePath,{details:input,previousId:source.id ?? null},images);
        await open("my-rescues");
        message("建档申请已提交");
        const saved=await api(rescuePath+"/"+result.id);
        message("建档申请已提交 · "+saved.applicationNo);
      });
  }

  function reviewActions(box,prefix,item,ownField,redraw) {
    if (item.status!==0) return;
    if (item[ownField]===session.id) {
      box.append(text("p","本人提交的记录须由其他管理员审核。","callout"));
      return;
    }
    const review = approved => editor(approved ? "审核通过" : "审核驳回",
      [{name:"reason",label:approved ? "审核意见（选填）" : "驳回原因",required:!approved,multiline:true,max:500}],
      {},async values=>{
        const result=await api(prefix+"/"+item.id+"/review","POST",{approved,...values});
        await redraw(result);
        message(approved ? "审核通过" : "已记录驳回");
      });
    const controls=buttons(action("审核通过",()=>review(true),"button"),action("审核驳回",()=>review(false),"button secondary"));
    controls.classList.add("record-actions");
    box.append(controls);
  }

  function rescueEntries(host,mine) {
    const list=panel(host);
    const extra=text("div",null,"subsection");
    extra.id="rescue-detail";
    const load=records(list,rescuePath,["申请编号","动物名称","申请人","状态","操作"],row=>
      [row.applicationNo,row.animalName,row.applicantName,status(applicationStatus[row.status]),
        action("查看详情",()=>show(row.id))],
      [{name:"status",label:"申请状态",options:reviewFilters}],{mine,status:mine ? selectedOption("status",["0","1","2"]) : 0});
    host.append(extra);
    async function show(id) {
      const item=await api(rescuePath+"/"+id);
      const pictures=await api(rescuePath+"/"+id+"/photos");
      extra.replaceChildren();
      const box=panel(extra,"救助申请详情");
      details(box,[["申请编号",item.applicationNo],["原申请记录 ID",item.previousId],["名称",item.animalName],
        ["种类",item.species],["品种",item.breed],["救助时间",date(item.rescueTime)],["救助地点",item.rescueLocation],
        ["初始健康情况",item.healthDescription],["性格",item.personality],["状态",applicationStatus[item.status]],
        ["审核时间",date(item.reviewedAt)],["审核人",item.reviewerName],["审核意见",item.reviewComment]]);
      gallery(box,pictures);
      if (!mine) reviewActions(box,rescuePath,item,"applicantId",async()=>{await load();await show(id);});
      if (mine && item.status===2) box.append(action("补充后重新申请",()=>open("rescue-form",item),"button"));
      if (item.animalId) box.append(action("查看正式档案",()=>open("archives",{id:item.animalId}),"button secondary"));
      box.scrollIntoView({block:"nearest"});
    }
  }

  async function archivesScreen(host,selected) {
    const list=panel(host);
    const extra=text("div",null,"subsection");
    extra.id="archive-detail";
    const load=records(list,archivePath,["动物编号","名称","种类","品种","状态","操作"],row=>
      [row.animalNo,row.animalName,row.species,row.breed,status(life[row.status]),action("查看档案",()=>show(row.id))],
      [{name:"q",label:"编号或名称"},{name:"species",label:"种类",options:[["","全部"],...species]},
        {name:"breed",label:"品种",options:[["","全部"],...breeds]},
        {name:"status",label:"生命周期",options:[["","全部"],...life.map((label,i)=>[i,label])]},
        {name:"rescueFrom",label:"救助日期起",type:"date"},{name:"rescueTo",label:"救助日期止",type:"date"}]);
    host.append(extra);
    if (selected.id) await show(selected.id);

    async function show(id) {
      const item=await api(archivePath+"/"+id);
      const pictures=await api(archivePath+"/"+id+"/photos");
      extra.replaceChildren();
      const summary=panel(extra,"正式档案 · "+item.animalName);
      details(summary,[["动物编号",item.animalNo],["档案 ID",item.id],["种类",item.species],["品种",item.breed],
        ["性别",gender[item.gender]],["预估月龄",item.estimatedAgeMonths],["救助时间",date(item.rescueTime)],
        ["救助地点",item.rescueLocation],["初始健康情况",item.healthDescription],["性格",item.personality],["生命周期",life[item.status]]]);
      const controls=[];
      if (has("care:create")) controls.push(action("录入养护",()=>open("care-form",{animalId:id})));
      if (has("medical:submit")) controls.push(action("提交医疗",()=>open("medical-form",{animalId:id})));
      if (manager) {
        if ([0,1,2].includes(item.status)) controls.push(link("患病或离世联动","/adoption-admin.html?incident="+id,"button secondary small"));
        controls.push(action("编辑基础档案",()=>editor("编辑基础档案",detailSpecs,{...item,rescueTime:item.rescueTime.slice(0,16)},
          async input=>{ await api(archivePath+"/"+id,"PUT",requestData(input,detailSpecs)); await load(); await show(id); message("资料已保存"); })));
        const targets=([[1,3],[0,3],[3],[]][item.status] ?? []).map(code=>[code,life[code]]);
        if (targets.length) controls.push(action("变更生命周期",()=>editor("变更生命周期",
          [{name:"status",label:"目标状态",options:targets},{name:"reason",label:"变更原因",required:true,max:500,multiline:true}],
          {},async value=>{await api(archivePath+"/"+id+"/status","POST",value);await load();await show(id);message("生命周期已更新");})));
      }
      summary.append(buttons(...controls));

      const photosBox=panel(extra,"动物照片");
      gallery(photosBox,pictures,manager ? photo=>action("照片设置",()=>editor("照片设置",
        [{name:"sortOrder",label:"排序",required:true,type:"number"},{name:"cover",label:"封面",options:trueFalse},
          {name:"visible",label:"公众可见",options:trueFalse}],photo,async value=>{
          await api(archivePath+"/"+id+"/photos/"+photo.id,"PUT",{sortOrder:value.sortOrder,cover:value.cover==="true",visible:value.visible==="true"});
          await show(id);message("照片设置已更新");
        })) : null);
      if (manager) animalForm(photosBox,"archive-photo-upload",[],{},"添加照片",{required:true,label:"正式档案照片（1–6 张）"},
        async (_input,images)=>{await postFiles(archivePath+"/"+id+"/photos",null,images);await show(id);message("照片已添加，等待设置可见性");});

      const health=panel(extra,"已审核医疗记录");
      const vaccinePlan=panel(health,"后续接种计划");
      const vaccines=await api(ani+"/reminders/vaccines?animal="+id);
      table(vaccinePlan,["疫苗","最近接种","计划日期"],vaccines.slice(0,50).map(row=>[row.vaccine_name ?? row.medical_title,date(row.medical_time),row.due_date]));
      records(health,archivePath+"/"+id+"/medical",["事项","类别","医疗日期","治疗结果","下次到期"],row=>
        [row.medicalTitle,medicalLabels[row.medicalType],date(row.medicalTime),row.treatmentResult,row.nextDueDate]);
      if (manager || has("care:create")) {
        const care=panel(extra,manager ? "养护记录" : "本人养护记录");
        records(care,carePath,["时间","养护内容","异常","异常描述"],row=>
          [date(row.careTime),row.careContent,row.abnormal ? "有异常" : "正常",row.abnormalDescription],[],{animal:id});
      }
      const history=panel(extra,"生命周期历史");
      records(history,archivePath+"/"+id+"/history",["时间","原状态","新状态","变更原因","操作人"],row=>
        [date(row.changedAt),row.previousStatus===null ? "初建" : life[row.previousStatus],life[row.newStatus],row.changeReason,row.operatorName]);
      summary.scrollIntoView({block:"nearest"});
    }
  }

  function medicalForm(host,item={}) {
    const box=panel(host,item.id ? "补充医疗资料重新提交" : "记录医疗处置");
    if (item.id) box.append(text("p","原医疗记录 "+item.medicalNo+"，凭证可重新上传。","callout"));
    animalForm(box,"medical-form",medicalSpecs,{...item,medicalTime:item.medicalTime?.slice(0,16)},"提交医疗记录",
      {required:false,label:"诊疗资料（最多 4 张）"},async (input,images)=>{
        await postFiles(medicalPath,{...input,previousId:item.id ?? null},images);
        await open("my-medical");
        message("医疗记录已提交，待管理员审核");
      });
  }

  function medicalEntries(host,mine) {
    const list=panel(host);
    const extra=text("div",null,"subsection");
    extra.id="medical-detail";
    const load=records(list,medicalPath,["编号","动物","事项","医疗类别","状态","操作"],row=>
      [row.medicalNo,row.animalName,row.medicalTitle,medicalLabels[row.medicalType],status(applicationStatus[row.status]),
        action("查看详情",()=>show(row.id))],
      [{name:"status",label:"审核状态",options:reviewFilters}],{mine,status:mine ? selectedOption("status",["0","1","2"]) : 0});
    host.append(extra);
    async function show(id) {
      const item=await api(medicalPath+"/"+id);
      const attachments=await api(medicalPath+"/"+id+"/attachments");
      extra.replaceChildren();
      const box=panel(extra,"医疗记录详情");
      details(box,[["医疗编号",item.medicalNo],["原医疗记录 ID",item.previousId],["动物",item.animalName],
        ["类别",medicalLabels[item.medicalType]],["事项",item.medicalTitle],["时间",date(item.medicalTime)],["机构",item.hospitalName],
        ["治疗描述",item.medicalDescription],["治疗结果",item.treatmentResult],["下次到期",item.nextDueDate],
        ["状态",applicationStatus[item.status]],["审核人",item.reviewerName],["审核时间",date(item.reviewedAt)],
        ["审核意见",item.reviewComment]]);
      const files=text("div",null,"actions");
      attachments.forEach(item=>files.append(link("下载 "+item.fileName,ani+"/medical-files/"+item.id,"button secondary")));
      box.append(files);
      if (!mine) reviewActions(box,medicalPath,item,"submittedBy",async()=>{await load();await show(id);});
      if (mine && item.status===2) box.append(action("补充后重新提交",()=>open("medical-form",item),"button"));
      box.scrollIntoView({block:"nearest"});
    }
  }

  function careForm(host,item={}) {
    const box=panel(host,"日常养护与异常观察");
    const specs=[animalId,{name:"careTime",label:"养护时间",required:true,type:"datetime-local"},
      {name:"feedingStatus",label:"饮食",max:100},{name:"mentalStatus",label:"精神状态",max:100},
      {name:"healthObservation",label:"健康观察",multiline:true,max:4000},
      {name:"careContent",label:"养护内容",multiline:true,required:true,max:4000},
      {name:"abnormal",label:"是否异常",options:trueFalse},
      {name:"abnormalDescription",label:"异常描述（标记异常时必填）",multiline:true,max:4000}];
    animalForm(box,"care-form",specs,item,"保存养护记录",null,async input=>{
      await api(carePath,"POST",input);await open("care-list");message("养护记录已保存");
    });
  }

  function careScreen(host) {
    records(panel(host),carePath,["动物","记录人","时间","养护内容","异常","异常描述"],row=>
      [row.animalName,row.recorderName,date(row.careTime),row.careContent,row.abnormal ? "有异常" : "正常",row.abnormalDescription],
      [{name:"abnormal",label:"异常筛选",options:[["","全部"],[true,"异常"],[false,"正常"]]}]);
  }

  const requestedAnimal = routeOptions().get("animal");
  await open(routeOptions().get("tab") || "archives",requestedAnimal && /^[1-9][0-9]*$/.test(requestedAnimal)
    ? {id:Number(requestedAnimal)} : {});
  if (requestedAnimal) find("#archive-detail")?.scrollIntoView({block:"start"});
}

(async () => {
  try {
    const session=await navigation();
    if (page==="animal-work") await animalWorkbench(session);
    else await publicAnimalsPage(session);
  } catch (error) { message(error.message,true); }
})();
