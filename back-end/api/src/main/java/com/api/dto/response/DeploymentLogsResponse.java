
package com.api.dto.response;

public record DeploymentLogsResponse(

    Long applicationId,
    int lines,
    String logs

) {
}
