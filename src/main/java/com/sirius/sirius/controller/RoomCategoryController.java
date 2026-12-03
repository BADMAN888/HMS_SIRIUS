
package com.sirius.sirius.controller;

import org.springframework.security.access.prepost.PreAuthorize;
import com.sirius.sirius.dto.RoomCategoryRequest;
import com.sirius.sirius.dto.RoomCategoryResponse;
import com.sirius.sirius.service.hotel.RoomCategoryService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/room-category")
@RequiredArgsConstructor
@Validated
@PreAuthorize("hasAnyRole('ADMIN','HOTEL_ADMIN')")
public class RoomCategoryController {

    private final RoomCategoryService roomCategoryService;

    @PreAuthorize("@hotelAccess.canAccessCategory(#p0)")
    @GetMapping("/{id}")
    public ResponseEntity<RoomCategoryResponse> getById(
            @PathVariable @Positive Long id
    ) {
        return ResponseEntity.ok(
                roomCategoryService.getById(id)
        );
    }

    @PreAuthorize("@hotelAccess.hasAssignedHotel()")
    @GetMapping
    public ResponseEntity<List<RoomCategoryResponse>> getAll() {
        return ResponseEntity.ok(
                roomCategoryService.getAll()
        );
    }

    @PreAuthorize("@hotelAccess.canAccessHotel(#p0)")
    @GetMapping("/by-hotel/{hotelId}")
    public ResponseEntity<List<RoomCategoryResponse>> getAllByHotelId(
            @PathVariable @Positive Long hotelId
    ) {
        return ResponseEntity.ok(
                roomCategoryService.getAllByHotelId(hotelId)
        );
    }

    @PreAuthorize("hasAnyRole('ADMIN','HOTEL_ADMIN') and @hotelAccess.canAccessHotel(#p0.hotelId())")
    @PostMapping
    public ResponseEntity<RoomCategoryResponse> create(
            @Valid @RequestBody RoomCategoryRequest request
    ) {
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(roomCategoryService.create(request));
    }

    @PreAuthorize("hasAnyRole('ADMIN','HOTEL_ADMIN') and @hotelAccess.canAccessCategory(#p0) and @hotelAccess.canAccessHotel(#p1.hotelId())")
    @PutMapping("/{id}")
    public ResponseEntity<RoomCategoryResponse> update(
            @PathVariable @Positive Long id,
            @Valid @RequestBody RoomCategoryRequest request
    ) {
        return ResponseEntity.ok(
                roomCategoryService.update(id, request)
        );
    }

    @PreAuthorize("hasAnyRole('ADMIN','HOTEL_ADMIN') and @hotelAccess.canAccessCategory(#p0)")
    @DeleteMapping("/{id}")
    public ResponseEntity<String> delete(
            @PathVariable @Positive Long id
    ) {
        roomCategoryService.delete(id);

        return ResponseEntity.ok(
                "Room category with id: " + id + " successfully deleted"
        );
    }
}
