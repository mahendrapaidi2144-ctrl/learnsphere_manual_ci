package com.learnsphere.web;

/** Status code and JSON body for one API call. */
public record ApiResponse(int status, String body) {

    public static ApiResponse ok(String body) {
        return new ApiResponse(200, body);
    }

    public static ApiResponse notFound(String body) {
        return new ApiResponse(404, body);
    }
}
