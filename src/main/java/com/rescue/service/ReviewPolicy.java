package com.rescue.service;

import com.rescue.common.Input;
import com.rescue.common.Problem;

public final class ReviewPolicy {
    private ReviewPolicy() {}

    public static void pending(long actor,long submitter,int currentStatus) {
        if (actor == submitter) throw Problem.forbidden("提交人与审核人必须不同");
        if (currentStatus != 0) throw Problem.conflict("记录已审核或不在待审核状态");
    }

    public static String reason(boolean approved,String reason) {
        return approved ? Input.optional(reason,500,"审核意见") : Input.text(reason,500,"驳回原因");
    }
}

