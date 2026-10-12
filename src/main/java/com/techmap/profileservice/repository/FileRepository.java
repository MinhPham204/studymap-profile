package com.techmap.profileservice.repository;

import com.techmap.profileservice.config.MultipartSupportConfig;
import com.techmap.profileservice.dto.ApiResponse;
import com.techmap.profileservice.dto.file.response.FileResponse;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.multipart.MultipartFile;

@FeignClient(name = "file-service", url = "${file-service.url}", configuration = MultipartSupportConfig.class)
public interface FileRepository {
    @PostMapping(value = "/media/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    ApiResponse<FileResponse> uploadFile(@RequestPart("file") MultipartFile file);
}
