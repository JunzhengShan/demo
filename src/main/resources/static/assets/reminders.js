"use strict";

(async () => {
  try {
    const session = await navigation();
    const root = "/api/admin/reminders";
    const vaccine = v2Section("疫苗接种计划");
    const vaccines = text("div");
    vaccine.append(vaccines);
    async function loadVaccines(number = 1) {
      const rows = await api(root+"/vaccines?page="+number);
      v2Page(vaccines,rows,["动物","疫苗","最近接种","下次接种","提醒"],row => [
        row.animal_name,row.vaccine_name ?? row.medical_title,date(row.medical_time),row.due_date,status(dueLabel[row.due_status])
      ],number,loadVaccines);
    }
    const follow = v2Section("领养回访计划");
    const follows = text("div");
    const stages = {0:"待分配",1:"待执行",2:"待审核",4:"待补充"};
    const options = session.permissions.includes("adoption:followup:manage") ? await api("/api/admin/adoption/candidates?home=false") : [];
    const filter = v2Filter(follow,[
      {name:"assignee",label:"负责人",options:[["","全部"],...options.map(user => [user.id,user.nickname])]},
      {name:"status",label:"任务状态",options:[["","全部"],...Object.entries(stages)]},
      {name:"due",label:"日期状态",options:[["","全部"],...["UPCOMING","DUE","OVERDUE"].map(key => [key,dueLabel[key]])]}
    ],{},loadFollows);
    follow.append(link("管理回访任务","/adoption-admin.html?tab=follows","button secondary"),follows);
    async function loadFollows(number = 1) {
      const rows = await api(root+"/follows?"+param({...Object.fromEntries(new FormData(filter)),page:number}));
      v2Page(follows,rows,["任务","动物","负责人","计划日","任务状态","提醒"],row => [
        "#"+row.id,row.animal_name,row.assignee ?? "未分配",row.due_date,stages[row.status],status(dueLabel[row.due_status])
      ],number,loadFollows);
    }
    await loadVaccines();
    if (session.permissions.includes("adoption:followup:manage")) await loadFollows();
    else follow.hidden = true;
  } catch (error) { message(error.message,true); }
})();
