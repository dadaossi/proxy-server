package com.experimental.proxy.scheduler.core;

/**
 * 任务执行结果
 */
public class TaskResult {
    private final boolean success;
    private final boolean limited;
    private final String responseData;
    private final String errorMessage;

    private TaskResult(boolean success, boolean limited, String responseData, String errorMessage) {
        this.success = success;
        this.limited = limited;
        this.responseData = responseData;
        this.errorMessage = errorMessage;
    }

    public static TaskResult success(String responseData) {
        return new TaskResult(true, false, responseData, null);
    }

    public static TaskResult limited() {
        return new TaskResult(false, true, null, null);
    }

    public static TaskResult failure(String errorMessage) {
        return new TaskResult(false, false, null, errorMessage);
    }

    public boolean isSuccess() { return success; }
    public boolean isLimited() { return limited; }
    public String getResponseData() { return responseData; }
    public String getErrorMessage() { return errorMessage; }
}