package com.outbroker.controller;

import com.outbroker.common.ApiResponse;
import com.outbroker.dto.PropertyDtos;
import com.outbroker.service.CustomerPropertyService;
import com.outbroker.service.PropertyImageService;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.concurrent.TimeUnit;

@RestController
@RequestMapping("/api/v1")
public class CustomerPropertyController {

    private final CustomerPropertyService customerPropertyService;
    private final PropertyImageService propertyImageService;

    public CustomerPropertyController(
            CustomerPropertyService customerPropertyService,
            PropertyImageService propertyImageService
    ) {
        this.customerPropertyService = customerPropertyService;
        this.propertyImageService = propertyImageService;
    }

    @PostMapping("/properties")
    public ResponseEntity<ApiResponse<PropertyDtos.PropertySummaryDto>> submitProperty(
            @Valid @RequestBody PropertyDtos.CreatePropertyRequest request,
            Authentication authentication
    ) {
        Long userId = (Long) authentication.getPrincipal();
        PropertyDtos.PropertySummaryDto created = customerPropertyService.submitProperty(userId, request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Property submitted and queued for mandatory Admin approval.", created));
    }

    @PostMapping(value = "/properties/{propertyId:[0-9]+}/images", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponse<PropertyDtos.PropertyImageDto>> uploadPropertyImage(
            @PathVariable Long propertyId,
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "cover", required = false) Boolean cover,
            Authentication authentication
    ) {
        Long userId = (Long) authentication.getPrincipal();
        PropertyDtos.PropertyImageDto uploaded = propertyImageService.uploadHousePhoto(userId, propertyId, file, cover);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("House photograph uploaded to private storage.", uploaded));
    }

    @GetMapping("/properties/{propertyId:[0-9]+}/images/{imageId:[0-9]+}/content")
    public ResponseEntity<byte[]> getPropertyImageContent(
            @PathVariable Long propertyId,
            @PathVariable Long imageId,
            Authentication authentication
    ) {
        PropertyImageService.LoadedPropertyImage loaded =
                propertyImageService.loadHousePhotoContent(propertyId, imageId, authentication);
        CacheControl cacheControl = loaded.approvedPublic()
                ? CacheControl.maxAge(5, TimeUnit.MINUTES).cachePublic()
                : CacheControl.noStore();
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(loaded.contentType()))
                .cacheControl(cacheControl)
                .header("X-Content-Type-Options", "nosniff")
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline")
                .body(loaded.bytes());
    }

    @PutMapping("/properties/{propertyId}")
    public ResponseEntity<ApiResponse<PropertyDtos.PropertySummaryDto>> updateProperty(
            @PathVariable Long propertyId,
            @Valid @RequestBody PropertyDtos.CreatePropertyRequest request,
            Authentication authentication
    ) {
        Long userId = (Long) authentication.getPrincipal();
        PropertyDtos.PropertySummaryDto updated = customerPropertyService.updateProperty(userId, propertyId, request);
        return ResponseEntity.ok(ApiResponse.ok("Property updated.", updated));
    }

    @DeleteMapping("/properties/{propertyId}")
    public ResponseEntity<ApiResponse<PropertyDtos.PropertySummaryDto>> archiveOwnProperty(
            @PathVariable Long propertyId,
            Authentication authentication
    ) {
        Long userId = (Long) authentication.getPrincipal();
        PropertyDtos.PropertySummaryDto archived = customerPropertyService.softDeleteOwnProperty(userId, propertyId);
        return ResponseEntity.ok(ApiResponse.ok("Property archived safely.", archived));
    }

    @PostMapping("/properties/{propertyId}/report")
    public ResponseEntity<ApiResponse<Void>> reportProperty(
            @PathVariable Long propertyId,
            @RequestBody PropertyDtos.CreatePropertyReportRequest request,
            Authentication authentication
    ) {
        Long userId = (Long) authentication.getPrincipal();
        customerPropertyService.reportProperty(
                userId,
                propertyId,
                request != null ? request.reasonCategory() : null,
                request != null ? request.details() : null
        );
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Property report submitted for administrator review.", null));
    }

    @GetMapping("/properties/mine")
    public ResponseEntity<ApiResponse<List<PropertyDtos.PropertySummaryDto>>> getMyProperties(
            Authentication authentication
    ) {
        Long userId = (Long) authentication.getPrincipal();
        return ResponseEntity.ok(ApiResponse.ok(
                "Owner listings retrieved",
                customerPropertyService.getOwnerProperties(userId)
        ));
    }

    @GetMapping("/properties/{propertyId:[0-9]+}")
    public ResponseEntity<ApiResponse<PropertyDtos.PropertySummaryDto>> getPropertyById(
            @PathVariable Long propertyId,
            Authentication authentication
    ) {
        Long requesterId = (authentication != null && authentication.getPrincipal() instanceof Long id)
                ? id
                : null;
        return ResponseEntity.ok(ApiResponse.ok(
                "Property retrieved",
                customerPropertyService.getPropertyById(propertyId, requesterId)
        ));
    }

    @GetMapping("/search/properties")
    public ResponseEntity<ApiResponse<PropertyDtos.PagedResponse<PropertyDtos.PropertySummaryDto>>> searchApproved(
            @RequestParam(required = false) String purpose,
            @RequestParam(required = false) String city,
            @RequestParam(required = false) String locality,
            @RequestParam(required = false) Integer bhk,
            @RequestParam(required = false) Long minPrice,
            @RequestParam(required = false) Long maxPrice,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Approved listings retrieved",
                customerPropertyService.searchApprovedProperties(
                        purpose, city, locality, bhk, minPrice, maxPrice, page, size
                )
        ));
    }
}
