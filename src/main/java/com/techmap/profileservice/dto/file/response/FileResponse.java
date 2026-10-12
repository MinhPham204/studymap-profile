package com.techmap.profileservice.dto.file.response;

import lombok.*;
import lombok.experimental.FieldDefaults;

@Data
@FieldDefaults(level = AccessLevel.PRIVATE)
@NoArgsConstructor
@AllArgsConstructor
@Getter
public class FileResponse {
    String originalFileName;
     String url;
}
