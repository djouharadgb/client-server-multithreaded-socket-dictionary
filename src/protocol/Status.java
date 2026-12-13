package protocol;

/** Codes de reponse (style SMTP/HTTP). */
public enum Status {
    OK(200),            
    SUGGESTIONS(210),   
    HELP(211),         
    PONG(212),         
    BYE(221),          
    BAD_REQUEST(400),   
    UNKNOWN_COMMAND(401),
    NOT_FOUND(404),     
    SERVER_ERROR(500);  

    private final int code;
    Status(int code) { this.code = code; }
    public int code() { return code; }

    public static Status fromCode(int code) {
        for (Status s : values()) if (s.code == code) return s;
        return null;
    }
}
