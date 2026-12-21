package ru.ithub.desk.ticket;

public enum Status {
    NEW,
    IN_PROGRESS,
    RESOLVED,
    CANCELLED;

    public boolean isOpen() {
        return this == NEW || this == IN_PROGRESS;
    }

    public boolean allows(Status next) {
        return switch (this) {
            case NEW -> next == IN_PROGRESS || next == CANCELLED;
            case IN_PROGRESS -> next == RESOLVED || next == CANCELLED;
            case RESOLVED, CANCELLED -> false;
        };
    }
}
