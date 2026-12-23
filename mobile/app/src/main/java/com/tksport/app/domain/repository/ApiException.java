package com.tksport.app.domain.repository;
public final class ApiException extends Exception {
    public final int status;
    public final String responseBody;
    public ApiException(int status,String message){this(status,message,null);}
    public ApiException(int status,String message,String body){super(message);this.status=status;responseBody=body;}
}
