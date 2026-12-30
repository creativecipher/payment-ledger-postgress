package com.coder.transaction_service.dto.resDto;

import lombok.AllArgsConstructor;
import lombok.Getter;
import org.springframework.data.domain.Page;

import java.util.List;

@Getter
@AllArgsConstructor
public class PageResponse<T> {
    private List<T> items;
    private long total;
    private int page; // the first page is 1
    private int pageCount;

    public static <T> PageResponse<T> of(Page<T> page){
        return new PageResponse<>(page.getContent(), page.getTotalElements(), page.getNumber()+1, Math.max(1,page.getTotalPages()));
    }
}
