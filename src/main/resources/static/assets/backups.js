"use strict";

(async () => {
  try {
    await navigation();
    const path = "/api/admin/backups";
    const section = v2Section("手动备份");
    const listing = text("div"), progress=text("p",null,"v2-summary");
    progress.setAttribute("role","status");
    const renderList=v2Loader(listing);
    let posting=false, selected=1, timer, disposed=false;
    const size=value=>value==null ? "—" : Number(value)<1048576 ? (Number(value)/1024).toFixed(1)+" KB" : (Number(value)/1048576).toFixed(1)+" MB";
    const create = action("发起备份",() => {
      const dialog=editor("生成数据库及附件备份",[],{},async () => {
      dialog.close();
      posting=true;
      progress.textContent="正在生成备份，完成后会显示下载入口。请等待，不要重复发起。";
      create.disabled=true;
      try {
        const job=api(path,"POST").then(result=>({result}),error=>({error}));
        // Keep the existing synchronous API contract; observe its persisted RUNNING state separately.
        await load(1,true);
        const outcome=await job;
        if (outcome.error) throw outcome.error;
        const result=outcome.result;
        message("备份已完成，大小 "+size(result.bytes)+"。");
      } catch (error) {
        message(error.message+"。请查看列表确认最终状态后再重试。",true);
      } finally {
        posting=false;
        await load(1,true);
      }
      });
      find("button:not([type=button])",dialog).textContent="确认备份";
    },"button");
    create.disabled=true;
    const help = text("p","备份包含业务数据、附件和加密恢复配置。建议在业务较少时操作，并将下载包保存在受控位置。","v2-muted");
    section.append(help,create,progress,listing);
    async function load(number = 1, quiet = false) {
      selected=number;
      clearTimeout(timer);
      await renderList(() => api(path+"?page="+number),data => {
        const running=data.items.some(row=>row.status==="RUNNING");
        create.disabled=!data.configured || posting || running;
        help.textContent=data.configured
          ? "备份包含业务数据、附件和加密恢复配置。建议在业务较少时操作，并将下载包保存在受控位置。"
          : "备份尚未启用，请管理员按使用说明配置本机备份工具和恢复密钥。";
        progress.textContent=posting || running ? "备份执行中 · 正在自动更新状态" : "备份列表已更新";
        const statuses={SUCCESS:"成功",FAILED:"失败",RUNNING:"执行中"};
        v2Page(listing,data.items,["开始时间","耗时","操作人","结果","大小","下载与校验"],row => {
          const label=status(statuses[row.status]);
          if (row.status==="FAILED") label.classList.add("negative");
          if (row.status==="RUNNING") label.classList.add("pending");
          const checksum=text("details");
          checksum.append(text("summary","查看 SHA-256"),text("code",row.sha256,"v2-checksum"));
          return [date(row.started_at),row.finished_at ? Math.max(0,Math.round((v2Time(row.finished_at)-v2Time(row.started_at))/1000))+" 秒" : "执行中",
            row.operator,label,size(row.file_size),
            row.status==="SUCCESS" ? buttons(link("下载备份",path+"/"+row.id+"/file","button secondary"),checksum)
              : row.status==="FAILED" ? text("span","请检查备份工具、连接和磁盘空间后重新发起。","v2-muted") : "完成后可下载"];
        },number,load);
        if ((posting || running) && !disposed) timer=setTimeout(()=>void load(selected,true),2500);
      },{quiet});
    }
    section.append(action("刷新状态",()=>load(selected)));
    window.addEventListener("pagehide",()=>{disposed=true;clearTimeout(timer);});
    window.addEventListener("pageshow",event=>{if(event.persisted){disposed=false;void load(selected);}});
    await load();
  } catch (error) { message(error.message,true); }
})();
