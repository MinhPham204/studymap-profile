package com.techmap.profileservice.dto.request;

import lombok.*;
import lombok.experimental.FieldDefaults;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PROTECTED)
public class PageRequestDto {
    int page;
    int size;
    SortType sortType;
}
enum SortType{
    ASC,
    DES
}
