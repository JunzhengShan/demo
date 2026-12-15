"use strict";

const adMe="/api/me/adoption", adAdmin="/api/admin/adoption", adTasks="/api/adoption/tasks";
const appStates=["待资质初审","待家访执行","待家访复核","待协议登记","领养成功","已驳回","已撤回","已终止"];
const taskStates=["待分配","待执行","待审核","审核通过","已驳回","已取消"];
const relStates=["—","有效","已退养","离世终止"];
const reviewStages=["—","资质初审","家访复核","协议登记"];
const adRoot=find("#adoption-content");
const note={name:"reason",label:"处理原因",required:true,multiline:true,max:500};
const yesNo=[[false,"否"],[true,"是"]];
const reasonField=(label,required=true)=>({...note,label,required});

function adoptionMultipart(path,data,files=[]) {
  const body=new FormData();
  body.append("data",new Blob([JSON.stringify(data)],{type:"application/json"}));
  for (const file of files) body.append("files",file);
  return api(path,"POST",body);
}

function adoptionForm(host,id,specs,values,caption,fileLabel,required,save) {
  const form=text("form",null,"record-editor");
  form.id=id;
  const grid=text("div",null,"field-grid");
  for (const spec of specs) {
    const control=field(spec,values);
    if (spec.multiline) control.classList.add("wide");
    grid.append(control);
  }
  form.append(grid);
  if (fileLabel) {
    const label=text("label",fileLabel);
    const input=text("input");
    input.type="file";
    input.name="files";
    input.accept="image/png,image/jpeg,.jpg,.jpeg,.png";
    input.multiple=true;
    input.required=required;
    label.append(input,text("small","最多 4 张 PNG 或 JPEG，每张 5 MiB。"));
    form.append(label);
  }
  form.append(text("button",caption,"button"));
  host.append(form);
  submit(form,data=>save(data,form.elements.files?.files ?? []));
}

async function downloadList(box,base,kind,id) {
  const data=await api(base+"/attachments/"+kind+"/"+id);
  if (!data.length) return;
  const line=text("div",null,"actions record-actions");
  for (const row of data) line.append(link("下载 "+row.fileName,base+"/files/"+row.id,"button secondary small"));
  box.append(line);
}

function applicationSummary(box,row) {
  details(box,[["申请编号",row.applicationNo],["动物",row.animalName],["状态",appStates[row.status]],
    ["提交时间",date(row.createdAt)],["实名姓名",row.realName],["联系方式",row.phone],["居住地址",row.address],
    ["居住环境",row.environment],["养宠经验",row.experience],["领养原因",row.reason],["承诺",row.commitment],
    ["上一份申请 ID",row.previousId],["结束原因",row.finishReason]]);
}

async function reviewHistory(host,base,id) {
  const review=await api(base+"/applications/"+id+"/reviews");
  const box=panel(host,"审批历史");
  const tableHost=text("div");
  box.append(tableHost);
  table(tableHost,["节点","结论","审核人","时间","审核说明"],review.map(row=>
    [reviewStages[row.stage],row.result ? "通过" : "驳回",row.reviewer,date(row.reviewedAt),row.comment]));
}

function relationSummary(box,row) {
  details(box,[["关系编号",row.relationNo],["动物",row.animalName],["协议编号",row.agreementNo],
    ["协议日期",row.agreementDate],["成立时间",date(row.adoptedAt)],["状态",relStates[row.status]],
    ["终止理由",row.endReason],["结束时间",date(row.endedAt)]]);
}

function taskLabel(row) {
  if (!row.assignee && (row.status===0 || row.status===4)) return "待重新分配";
  return taskStates[row.status];
}

function taskSummary(box,row,isHome) {
  details(box,[["动物",row.animalName],["任务状态",taskLabel(row)],["计划时间",isHome ? date(row.scheduledAt) : row.plannedDate],
    ["实际时间",isHome ? date(row.visitAt) : row.actualDate],["执行记录",row.content],
    [isHome ? "居住环境与照护条件" : "生活与健康",isHome ? row.environment : row.condition],
    [isHome ? "建议" : "异常说明",isHome ? (row.recommendation===null ? null : row.recommendation ? "建议领养" : "暂不建议") : row.abnormalDescription],
    ...(isHome ? [] : [["审核意见",row.reviewComment],["审核时间",date(row.reviewedAt)]])]);
}

async function taskHistory(box,base,path,row) {
  const data=await api(base+"/"+path+"/"+row.id+"/history");
  if (!data.length) return;
  const history=panel(box,"任务历史");
  const host=text("div");
  history.append(host);
  const labels={ASSIGN:"首次分配",REASSIGN:"重新分配",SUBMIT:"提交",QUALIFICATION_REVOKED:"资格取消",
    APPROVE:"审核通过",REJECT:"审核驳回",REQUEST_CHANGES:"退回补充"};
  table(host,["时间","操作","原执行人","新执行人","说明"],data.map(entry=>{
    let past=null;
    if (entry.snapshot) { try { past=JSON.parse(entry.snapshot); } catch { past=null; } }
    const cell=text("div",entry.reason);
    const snapshot=past?.record ?? past;
    if (snapshot?.content) {
      const disclosure=text("details");
      disclosure.append(text("summary","查看当时记录"),text("p",snapshot.content));
      if (snapshot.reviewComment && snapshot.reviewComment!==entry.reason) disclosure.append(text("p",snapshot.reviewComment));
      if (past?.attachmentIds?.length) {
        disclosure.append(text("p","本次附件编号 "+past.attachmentIds.join("、")));
      }
      cell.append(disclosure);
    }
    return [date(entry.occurredAt),labels[entry.eventCode] ?? entry.eventCode,entry.previousAssigneeId,entry.newAssigneeId,cell];
  }));
}

async function myAdoption(session) {
  const controls=panel(adRoot);
  controls.append(link("浏览待领养动物","/animals.html","text-link"));
  const editorSlot=text("div",null,"subsection");
  adRoot.append(editorSlot);
  const applications=panel(adRoot,"我的领养申请");
  applications.classList.add("module-section");
  const extra=text("div",null,"subsection");
  extra.id="adoption-application-detail";
  adRoot.append(extra);
  const statuses=appStates.map((label,id)=>[id,label]);
  const reload=records(applications,adMe+"/applications",["申请编号","动物","进度","结束原因","操作"],row=>
    [row.applicationNo,row.animalName,status(appStates[row.status]),row.finishReason,action("查看申请",()=>show(row.id))],
    [{name:"status",label:"审批状态",options:[["","全部"],...statuses]}]);

  async function makeApplication(animal,previous) {
    if (!session.permissions.includes("adoption:apply")) throw new Error("当前账号未获领养申请权限");
    const item=await api("/api/public/animals/"+animal);
    if (item.occupied) throw new Error("该动物已有有效申请，当前无法提交");
    const identity=await api("/api/me/identity");
    editorSlot.replaceChildren();
    const box=panel(editorSlot,previous ? "补充资料，重新申请 · "+item.animalName : "申请领养 · "+item.animalName);
    if (!identity.bound) {
      box.append(text("p","申请前需要完成实名登记。"),link("前往实名登记","/identity.html","button"));
      return;
    }
    box.append(text("p","姓名由已绑定信息生成。提交后进入资质初审。"));
    adoptionForm(box,"adoption-apply",[
      {name:"phone",label:"联系电话",type:"tel",required:true,max:20},{name:"address",label:"居住地址",required:true,max:500},
      ...[["environment","居住环境"],["experience","养宠经验"],["reason","申请原因"],["commitment","领养承诺"]]
        .map(([name,label])=>({name,label,required:true,multiline:true,max:4000}))
    ],previous ?? {},"提交领养申请","申请图片材料（可选）",false,async (input,files)=>{
      const result=await adoptionMultipart(adMe+"/applications",{...input,animalId:animal,previousId:previous?.id ?? null},files);
      editorSlot.replaceChildren();
      await reload();
      await show(result.id);
      message("领养申请已提交");
    });
    box.scrollIntoView({block:"nearest"});
  }

  async function show(id) {
    const row=await api(adMe+"/applications/"+id);
    extra.replaceChildren();
    const box=panel(extra,"领养申请详情");
    applicationSummary(box,row);
    await downloadList(box,adMe,"application",id);
    if (row.status<=3 && session.permissions.includes("adoption:withdraw")) {
      box.append(action("撤回申请",()=>editor("撤回领养申请",[reasonField("撤回原因")],{},async input=>{
        await api(adMe+"/applications/"+id+"/withdraw","POST",input);await reload();await show(id);message("申请已撤回");
      }),"button secondary"));
    }
    if (row.status===5) box.append(action("补充后重新申请",()=>makeApplication(row.animalId,row),"button"));
    await reviewHistory(extra,adMe,id);
    box.scrollIntoView({block:"nearest"});
  }
  const relations=panel(adRoot,"我的领养历史");
  relations.classList.add("module-section");
  const relationExtra=text("div",null,"subsection");
  adRoot.append(relationExtra);
  records(relations,adMe+"/relations",["关系编号","动物","协议编号","状态","操作"],row=>
    [row.relationNo,row.animalName,row.agreementNo,status(relStates[row.status]),action("查看关系",async()=>{
      relationExtra.replaceChildren();
      const box=panel(relationExtra,"领养关系详情");
      relationSummary(box,await api(adMe+"/relations/"+row.id));
      await downloadList(box,adMe,"relation",row.id);
    })]);
  const animal=new URLSearchParams(location.search).get("animal");
  if (animal && /^[0-9]+$/.test(animal)) await makeApplication(Number(animal),null);
}

async function adoptionConsole(session,manager) {
  const nav=find("#adoption-nav");
  const has=authority=>session.permissions.includes(authority);
  const screens = manager ? [
    ["applications","领养申请与审批",has("adoption:case:read"),appList],
    ["homes","家访任务管理",has("adoption:home-visit:assign"),(host)=>tasks(host,true)],
    ["relations","正式领养关系",has("adoption:relation:manage"),relationList],
    ["follows","回访计划及审核",has("adoption:followup:manage"),(host)=>tasks(host,false)],
    ["blacklist","领养黑名单",has("adoption:blacklist:manage"),blackList],
    ["incident","动物患病与离世",has("animal:archive:manage"),incident]
  ] : [
    ["homes","我的家访任务",has("adoption:home-visit:execute"),(host)=>tasks(host,true)],
    ["follows","我的回访任务",has("adoption:followup:execute"),(host)=>tasks(host,false)]
  ];
  const allowed=screens.filter(screen=>screen[2]);
  if (!allowed.length) throw new Error("当前账号没有领养工作权限");
  async function open(key) {
    const section=allowed.find(row=>row[0]===key) ?? allowed[0];
    for (const button of nav.children) {
      if (button.dataset.key===section[0]) button.setAttribute("aria-current","page");
      else button.removeAttribute("aria-current");
    }
    const header=text("header",null,"page-heading");
    header.append(text("p",manager ? "管理员工作台" : "志愿服务","eyebrow"),text("h1",section[1]));
    const host=text("div");
    adRoot.replaceChildren(header,host);
    await section[3](host);
    window.scrollTo(0,0);
  }
  for (const [key,label] of allowed) {
    const button=action(label,()=>open(key),"");
    button.dataset.key=key;
    nav.append(button);
  }

  function appList(host) {
    const list=panel(host);
    const detail=text("div",null,"subsection");
    detail.id="admin-application";
    const load=records(list,adAdmin+"/applications",["申请编号","动物","申请人","当前节点","操作"],row=>
      [row.applicationNo,row.animalName,row.realName,status(appStates[row.status]),action("处理申请",()=>show(row.id))],
      [{name:"status",label:"审批阶段",options:[["","全部"],...appStates.map((label,index)=>[index,label])]},
       ...(has("adoption:home-visit:assign") ? [{name:"unassigned",label:"家访分配",options:[["","全部"],["true","仅待首次分配"]]}] : [])],
      {status:selectedOption("status",appStates.map((_,index)=>String(index))),unassigned:selectedOption("unassigned",["true"])});
    host.append(detail);
    async function show(id) {
      const item=await api(adAdmin+"/applications/"+id);
      detail.replaceChildren();
      const box=panel(detail,"申请详情");
      applicationSummary(box,item);
      await downloadList(box,adAdmin,"application",id);
      const home=await api(adAdmin+"/homes?application="+id);
      if (home.items.length) {
        const record=panel(detail,"家访材料");
        taskSummary(record,home.items[0],true);
        await downloadList(record,adAdmin,"home",home.items[0].id);
      }
      await reviewHistory(detail,adAdmin,id);
      if (item.status===1 && has("adoption:home-visit:assign")) box.append(action(home.items.length ? "重新分配家访" : "分配家访",()=>
        assignHome(item.id,home.items[0],async()=>{await load();await show(id);}),"button"));
      const stage=({0:1,2:2,3:3})[item.status];
      const justExecuted=stage===2 && home.items[0]?.executedBy===session.id;
      if (stage && has("adoption:review") && (item.applicantId===session.id || justExecuted)) {
        box.append(text("p","本人事项由其他有权限的管理员审核。","callout"));
      }
      if (stage && has("adoption:review") && item.applicantId!==session.id && !justExecuted) {
        const decide=approved=>{
          if (stage===3 && approved) {
            const out=panel(detail,"登记协议并完成领养");
            adoptionForm(out,"adoption-agreement",[
              {name:"agreementNo",label:"协议编号",required:true,max:50},{name:"agreementDate",label:"协议日期",type:"date",required:true},
              reasonField("审核意见（选填）",false)
            ],{},"确认正式领养","协议扫描件（必传）",true,async(values,uploads)=>{
              await adoptionMultipart(adAdmin+"/applications/"+id+"/review/3",{...values,approved:true},uploads);
              await load();await show(id);message("正式领养已登记");
            });
            out.scrollIntoView({block:"nearest"});
            return;
          }
          editor(approved ? "确认"+reviewStages[stage]+"通过" : "驳回领养申请",
            [reasonField(approved ? "审核意见（选填）" : "驳回原因",!approved)],{},async values=>{
              await adoptionMultipart(adAdmin+"/applications/"+id+"/review/"+stage,{...values,approved});
              await load();await show(id);message(approved ? "审批已通过" : "申请已驳回");
            });
        };
        box.append(buttons(action(stage===3 ? "登记协议" : "审核通过",()=>decide(true),"button"),
          action("审核驳回",()=>decide(false),"button secondary")));
      }
      box.scrollIntoView({block:"nearest"});
    }
  }

  async function assignHome(application,current,refresh) {
    const options=(await api(adAdmin+"/candidates?home=true")).map(user=>[user.id,user.nickname+" · "+user.username]);
    if (!options.length) throw new Error("暂无可分配人员");
    editor(current ? "重新分配家访" : "分配家访",[
      {name:"assignee",label:"执行人",options,required:true},
      {name:"scheduledAt",label:"计划时间",type:"datetime-local",required:true},reasonField("分配原因",Boolean(current))
    ],{assignee:current?.assignee,scheduledAt:current?.scheduledAt?.slice(0,16)},async input=>{
      await api(adAdmin+"/applications/"+application+"/home","POST",{...input,assignee:Number(input.assignee)});
      await refresh();message("家访任务已分配");
    });
  }

  async function planFollow(relation,current,refresh) {
    const options=(await api(adAdmin+"/candidates?home=false")).map(user=>[user.id,user.nickname+" · "+user.username]);
    if (!options.length) throw new Error("暂无可分配人员");
    const existing = current ? null : await api(adAdmin+"/relations/"+relation);
    const shortcuts = existing ? [{name:"preset",label:"快捷计划",options:[["","使用手选日期"],["7D","领养后 7 天"],["1M","领养后 1 个月"],["3M","领养后 3 个月"]]}] : [];
    const dialog = editor(current ? "重新分配回访" : "创建回访计划",[
      {name:"assignee",label:"执行人",options,required:true},{name:"plannedDate",label:"计划日期",type:"date",required:true},
      ...shortcuts,reasonField("分配原因",Boolean(current))
    ],{assignee:current?.assignee,plannedDate:current?.plannedDate},async input=>{
      const {preset,...plan}=input;
      await api(current ? adAdmin+"/followups/"+current.id+"/assign" : adAdmin+"/relations/"+relation+"/followups",
        "POST",{...plan,assignee:Number(plan.assignee)});
      await refresh();message("回访任务已分配");
    });
    const preset=find('select[name="preset"]',dialog);
    preset?.addEventListener("change",()=>{
      if (!preset.value) return;
      const [year,month,day]=existing.adoptedAt.slice(0,10).split("-").map(Number);
      const date=new Date(Date.UTC(year,month-1,day));
      if (preset.value==="7D") date.setUTCDate(day+7);
      else {
        const target=month-1+Number(preset.value[0]);
        const last=new Date(Date.UTC(year,target+1,0)).getUTCDate();
        date.setUTCMonth(target,Math.min(day,last));
      }
      find('input[name="plannedDate"]',dialog).value=date.toISOString().slice(0,10);
    });
  }

  function relationList(host) {
    const list=panel(host);
    const extra=text("div",null,"subsection");
    extra.id="admin-relation";
    const load=records(list,adAdmin+"/relations",["关系编号","动物","协议编号","状态","操作"],row=>
      [row.relationNo,row.animalName,row.agreementNo,status(relStates[row.status]),action("查看领养关系",()=>show(row.id))]);
    host.append(extra);
    async function show(id) {
      const row=await api(adAdmin+"/relations/"+id);
      extra.replaceChildren();
      const box=panel(extra,"正式领养关系");
      relationSummary(box,row);
      await downloadList(box,adAdmin,"relation",id);
      if (row.status===1) {
        box.append(buttons(action("创建回访计划",()=>planFollow(id,null,()=>show(id)),"button"),
          action("办理退养",()=>editor("办理退养",[reasonField("退养原因")],{},async data=>{
            await api(adAdmin+"/relations/"+id+"/return","POST",data);await load();await show(id);message("退养已登记");
          }),"button secondary")));
      }
      const children=panel(extra,"回访计划与结果");
      records(children,adAdmin+"/followups",["任务","计划日期","状态","审核意见"],item=>
        [item.id,item.plannedDate,status(taskLabel(item)),item.reviewComment],[],{relation:id});
      box.scrollIntoView({block:"nearest"});
    }
  }

  async function tasks(host,isHome) {
    const path=isHome ? "homes" : "followups", base=manager ? adAdmin : adTasks;
    const list=panel(host), extra=text("div",null,"subsection");
    extra.id="adoption-task-detail";
    const load=records(list,base+"/"+path,["任务编号","动物","计划","状态","操作"],row=>
      [row.id,row.animalName,isHome ? date(row.scheduledAt) : row.plannedDate,status(taskLabel(row)),
        action("查看任务",()=>show(row.id))],
      [{name:"queue",label:"任务范围",options:[["","全部"],
        ...(manager ? [["reassign","待重新分配"],...(!isHome ? [["review","待审核"]] : [])] : [["work","待我处理"]])]}],
      {queue:selectedOption("queue",manager ? (isHome ? ["reassign"] : ["review","reassign"]) : ["work"])});
    host.append(extra);
    const requestedFollow=routeOptions().get("follow");
    if (!isHome && requestedFollow && /^[1-9][0-9]*$/.test(requestedFollow)) await show(Number(requestedFollow));
    async function show(id) {
      const row=await api(base+"/"+path+"/"+id);
      extra.replaceChildren();
      const box=panel(extra,isHome ? "家访任务详情" : "回访任务详情");
      taskSummary(box,row,isHome);
      if (!manager) box.append(text("p","地址及联系方式由管理员线下协调。","callout"));
      await downloadList(box,base,isHome ? "home" : "followup",id);
      if (manager && [0,1,4].includes(row.status) && (row.status!==4 || !isHome)) {
        box.append(action("重新分配任务",()=>isHome ? assignHome(row.applicationId,row,refresh) : planFollow(row.relationId,row,refresh),"button"));
      }
      if (manager && !isHome && row.status===2 && row.executedBy!==session.id) {
        const review=approved=>editor(approved ? "回访审核通过" : "退回回访补充",
          [reasonField(approved ? "审核意见（选填）" : "退回原因",!approved)],{},async values=>{
            await api(adAdmin+"/followups/"+id+"/review","POST",{...values,approved});
            await refresh();message(approved ? "回访已审核通过" : "回访已退回补充");
          });
        box.append(buttons(action("审核通过",()=>review(true),"button"),action("退回补充",()=>review(false),"button secondary")));
      }
      if (!manager && (row.status===1 || (!isHome && row.status===4))) {
        const labels=isHome ? [
          {name:"visitAt",label:"家访执行时间",type:"datetime-local",required:true},
          {name:"content",label:"家访记录",multiline:true,required:true,max:4000},
          {name:"environment",label:"居住环境与照护条件",multiline:true,required:true,max:4000},
          {name:"recommendation",label:"建议结果",options:[[1,"建议领养"],[0,"暂不建议"]]}
        ] : [
          {name:"actualDate",label:"实际回访日期",type:"date",required:true},
          {name:"condition",label:"动物生活与健康",multiline:true,required:true,max:4000},
          {name:"content",label:"回访记录",multiline:true,required:true,max:4000},
          {name:"abnormal",label:"是否异常",options:yesNo},
          {name:"abnormalDescription",label:"异常说明（异常时必填）",multiline:true,max:4000}
        ];
        adoptionForm(panel(extra,"提交执行记录"),"adoption-task-form",labels,{},"提交执行记录",isHome ? "家访照片" : "回访照片（可选）",isHome,
          async (input,files)=>{
            if (isHome) input.recommendation=Number(input.recommendation);
            else input.abnormal=input.abnormal==="true";
            await adoptionMultipart(adTasks+"/"+path+"/"+id+"/submit",input,files);
            await refresh();message(isHome ? "家访记录已提交" : "回访记录已提交");
          });
      }
      await taskHistory(extra,base,path,row);
      box.scrollIntoView({block:"nearest"});
      async function refresh() { await load();await show(id); }
    }
  }

  function blackList(host) {
    const box=panel(host);
    const load=records(box,adAdmin+"/blacklist",["账号 ID","用户名","状态","登记原因","解除原因","操作"],row=>
      [row.userId,row.username,status(row.status===1 ? "生效" : "已解除"),row.reason,row.removeReason,
        row.status===1 ? action("解除限制",()=>editor("解除领养限制",[reasonField("解除原因")],{},async values=>{
          await api(adAdmin+"/blacklist/"+row.id+"/release","POST",values);await load();message("领养限制已解除");
        })) : "—"]);
    box.prepend(action("登记领养黑名单",()=>editor("登记领养黑名单",[
      {name:"userId",label:"账号 ID（见账号管理）",type:"number",required:true},reasonField("登记原因")
    ],{},async values=>{await api(adAdmin+"/blacklist","POST",values);await load();message("领养限制已登记");}),"button"));
  }

  function incident(host) {
    const selected=new URLSearchParams(location.search).get("incident");
    const box=panel(host,"联动处理");
    box.append(text("p","处理待领养动物患病或动物离世。有效申请、关系及未完成任务将按当前状态一并处理。","callout"));
    adoptionForm(box,"adoption-incident",[
      {name:"animalId",label:"动物档案 ID",type:"number",required:true},
      {name:"status",label:"事件",options:[[0,"待领养动物患病"],[3,"动物离世"]]},reasonField("事件说明")
    ],{animalId:selected},"确认处理",null,false,async input=>{
      await api(adAdmin+"/animals/"+Number(input.animalId)+"/incident","POST",{status:Number(input.status),reason:input.reason});
      message("动物状态及关联业务已更新");
    });
  }
  await open(manager && routeOptions().has("incident") ? "incident" : routeOptions().get("tab") || allowed[0][0]);
  if (routeOptions().has("follow")) find("#adoption-task-detail")?.scrollIntoView({block:"start"});
}

(async()=>{
  try {
    const session=await navigation();
    if (page==="adoption") await myAdoption(session);
    else await adoptionConsole(session,page==="adoption-admin");
  } catch (error) { message(error.message,true); }
})();
