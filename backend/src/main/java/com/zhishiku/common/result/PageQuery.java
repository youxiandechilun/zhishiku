package com.zhishiku.common.result;

import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Data;

import java.time.LocalDate;

/**
 * 分页查询基类：各模块的查询条件继承它，Mapper XML 里用 #{offset} #{pageSize} 分页
 */
@Data
public class PageQuery {

    private static final int MAX_PAGE_SIZE = 200;

    private Integer pageNum = 1;
    private Integer pageSize = 10;
    /** 创建时间范围（日期选择器） */
    private LocalDate beginDate;
    private LocalDate endDate;

    @JsonIgnore
    public int getOffset() {
        return (getPageNum() - 1) * getPageSize();
    }

    public Integer getPageNum() {
        return pageNum == null || pageNum < 1 ? 1 : pageNum;
    }

    public Integer getPageSize() {
        if (pageSize == null || pageSize < 1) {
            return 10;
        }
        return Math.min(pageSize, MAX_PAGE_SIZE);
    }
}
