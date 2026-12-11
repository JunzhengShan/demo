"use strict";

(async () => {
  try {
    await navigation();
    const path = "/api/admin/backups";
    const section = v2Section("手动备份");
    const listing = text("div");
    const create = action("发起备份",() => editor("生成数据库及附件备份",[],{},async () => {
      const result = await api(path,"POST");
      message("备份已完成，大小 "+result.bytes+" 字节。");
      await load();
    }),"button");
    const help = text("p","下载包含业务数据、附件和加密恢复配置。请保存在受控位置。");
    section.append(help,create,listing);
    async function load(number = 1) {
      const data = await api(path+"?page="+number);
      create.disabled = !data.configured;
      if (!data.configured) help.textContent = "请在本机配置 mysqldump 和独立恢复密钥后启动应用。";
      const statuses = {SUCCESS:"成功",FAILED:"失败",RUNNING:"执行中"};
      v2Page(listing,data.items,["开始时间","结束时间","操作人","结果","大小（字节）","校验与下载"],row => [
        date(row.started_at),date(row.finished_at),row.operator,status(statuses[row.status]),row.file_size,
        row.status === "SUCCESS" ? buttons(link("下载备份",path+"/"+row.id+"/file","button secondary"),text("code",row.sha256)) : "—"
      ],number,load);
    }
    await load();
  } catch (error) { message(error.message,true); }
})();
