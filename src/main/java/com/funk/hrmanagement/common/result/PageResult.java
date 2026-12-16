package com.funk.hrmanagement.common.result;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.funk.hrmanagement.common.dto.PageQuery;
import lombok.Data;

import java.util.Collections;
import java.util.List;

/**
 * 分页响应包装
 */
@Data
public class PageResult<T> {
    /** 数据列表 */
    private List<T> records;
    /** 总记录数 */
    private long total;
    /** 当前页码 */
    private long pageNum;
    /** 每页条数 */
    private long pageSize;
    /** 总页数 */
    private long pages;

    public static <T> PageResult<T> of(IPage<T> page) {
        return of(page, page.getRecords());
    }

    public static <T> PageResult<T> of(IPage<?> page, List<T> records) {
        PageResult<T> result = new PageResult<>();
        result.setRecords(records);
        result.setTotal(page.getTotal());
        result.setPageNum(page.getCurrent());
        result.setPageSize(page.getSize());
        result.setPages(page.getPages());
        return result;
    }

    /** 查询前已知没有可见记录时，保留调用方请求的分页参数。 */
    public static <T> PageResult<T> empty(PageQuery query) {
        PageResult<T> result = new PageResult<>();
        result.setRecords(Collections.emptyList());
        result.setTotal(0);
        result.setPageNum(query.getPageNum());
        result.setPageSize(query.getPageSize());
        result.setPages(0);
        return result;
    }
}
