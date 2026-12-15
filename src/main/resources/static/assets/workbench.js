"use strict";

const workbenchGroups = {
  admin:[
    ["志愿资格与动物",[
      ["qualification","志愿资格待审","/admin.html?tab=volunteer-review"],
      ["rescue","建档待审","/animal-work.html?tab=rescue-review"],
      ["medical","医疗待审","/animal-work.html?tab=medical-review"]
    ]],
    ["领养与任务",[
      ["initial","资质初审","/adoption-admin.html?tab=applications&status=0"],
      ["homeAssign","首次分配家访","/adoption-admin.html?tab=applications&unassigned=true"],
      ["homeReassign","家访待重派","/adoption-admin.html?tab=homes&queue=reassign"],
      ["homeReview","家访复核","/adoption-admin.html?tab=applications&status=2"],
      ["agreement","协议登记","/adoption-admin.html?tab=applications&status=3"],
      ["followReview","回访待审","/adoption-admin.html?tab=follows&queue=review"],
      ["followReassign","回访待重派","/adoption-admin.html?tab=follows&queue=reassign"]
    ]],
    ["捐赠管理",[
      ["donationReview","待审核捐赠","/donation-admin.html?tab=review"],
      ["donationFunds","待到账确认","/donation-admin.html?tab=funds"],
      ["donationGoods","待物资接收","/donation-admin.html?tab=goods"],
      ["donationInbound","待关联入库处理","/donation-staff.html"]
    ]],
    ["到期提醒",[
      ["vaccineDue","疫苗到期","/reminders.html"],
      ["followDue","回访到期","/reminders.html"]
    ]],
    ["物资库存",[
      ["inbound","入库待审","/inventory.html?tab=inbound-review"],
      ["outbound","正常出库待审","/inventory.html?tab=outbound-review&type=1"],
      ["disposal","过期处置待审","/inventory.html?tab=outbound-review&type=2"]
    ]]
  ],
  volunteer:[
    ["待我执行",[
      ["home","待办家访","/adoption-tasks.html?tab=homes&queue=work"],
      ["follow","待办回访","/adoption-tasks.html?tab=follows&queue=work"]
    ]],
    ["我提交的待审记录",[
      ["rescue","救助申请","/animal-work.html?tab=my-rescues&status=0"],
      ["medical","医疗记录","/animal-work.html?tab=my-medical&status=0"],
      ["inbound","入库申请","/inventory.html?tab=my-inbound&status=0"],
      ["outbound","出库申请","/inventory.html?tab=my-outbound&status=0"]
    ]]
  ]
};

async function workQueue(host,scope) {
  async function load() {
    if (host.getAttribute("aria-busy")==="true") return;
    host.setAttribute("aria-busy","true");
    const refresh=action("刷新待办",load);
    try {
      const counts=await api("/api/workbench/"+scope);
      if (scope==="admin") Object.assign(counts,await api("/api/admin/reminders/summary"));
      host.replaceChildren();
      const sections=workbenchGroups[scope].map(([title,entries])=>[title,entries.filter(([key])=>Object.hasOwn(counts,key))])
        .filter(([,items])=>items.length);
      if (!sections.length) host.append(text("p","当前账号没有工作台待办权限。","empty"));
      for (const [title,items] of sections) {
        const section=text("section",null,"queue-section");
        const list=text("div",null,"queue-grid");
        for (const [key,label,path] of items) {
          const card=link("",path,"queue-card");
          card.dataset.queue=key;
          card.append(text("span",label),text("strong",counts[key]));
          card.setAttribute("aria-label",label+"，"+counts[key]+" 条");
          list.append(card);
        }
        section.append(text("h2",title),list);
        host.append(section);
      }
      host.append(refresh);
    } catch (error) {
      host.replaceChildren(text("p",error.message,"queue-error"),refresh);
    } finally { host.removeAttribute("aria-busy"); }
  }
  host.append(loadingText());
  await load();
  addEventListener("pageshow",event=>{ if (event.persisted && host.isConnected) void load(); });
}

function volunteerQuickLinks(session,host) {
  const links=[
    ["animal:rescue:submit","救助建档","/animal-work.html?tab=rescue-form"],
    ["animal:internal:read","查询动物档案","/animal-work.html?tab=archives"],
    ["animal:care:create","日常养护与异常上报","/animal-work.html?tab=care-form"],
    ["animal:medical:submit","提交医疗记录","/animal-work.html?tab=medical-form"],
    ["inventory:inbound:apply","入库申请","/inventory.html?tab=my-inbound"],
    ["inventory:outbound:apply","出库申请","/inventory.html?tab=my-outbound"],
    ["inventory:outbound:apply","过期物资处置","/inventory.html?tab=batches&expired=true"],
    ["donation:inbound:create","捐赠物资入库交接","/donation-staff.html"]
  ];
  for (const [permission,label,path] of links) if (session.permissions.includes(permission)) {
    host.append(link(label,path,"button secondary small"));
  }
  if (session.roles.includes("VOLUNTEER")) host.append(link("志愿服务报名与工时","/service.html","button secondary small"));
  host.append(link("我的资格与历史记录","/volunteer-application.html","text-link"));
}
