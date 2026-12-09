package ru.mealcard.utils.enums;

public enum BatchStatus {
    SENT("SENT"),
    SUCCESS("SUCCESS"),
    ERROR("ERROR");

    private final String value;

    BatchStatus(String value) {
        this.value = value;
    }

    public String getValue() {
        return value;
    }

    /*
      Определяет статус пачки по HTTP-коду ответа dispatcher'а.
     */
    public static BatchStatus fromHttpStatus(int httpStatus) {
        if (httpStatus == 202) {
            return SENT;
        }
        if (httpStatus >= 200 && httpStatus < 300) {
            return SUCCESS;
        }
        return ERROR;
    }
}
