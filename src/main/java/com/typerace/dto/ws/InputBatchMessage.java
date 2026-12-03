package com.typerace.dto.ws;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

public record InputBatchMessage(
        @Min(0) long seq,
        @NotNull @NotEmpty @Size(max = 50) List<@Valid KeystrokeEvent> events,
        @NotNull Long clientTs
) {
}
