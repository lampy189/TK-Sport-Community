package com.tksport.app.domain.repository;
import com.tksport.app.domain.model.ApiModels.*;
import java.util.List;
import java.util.Map;
public interface SportRepository {
    List<Center> centers() throws Exception;
    boolean resume() throws Exception;
    Challenge challenge() throws Exception;
    void login(String token,long center) throws Exception;
    void developmentLogin(String email,long center) throws Exception;
    Profile profile() throws Exception;
    Profile updateProfile(Profile profile) throws Exception;
    byte[] avatar(String path) throws Exception;
    boolean selectCenter(long id) throws Exception;
    Home home() throws Exception;
    byte[] productImage(long id) throws Exception;
    void markRead(long id) throws Exception;
    List<Card> courts(String day) throws Exception;
    Payment reserve(List<Card> slots,boolean referee) throws Exception;
    String exceptionStatus(long id) throws Exception;
    boolean requestException(long id,String reason) throws Exception;
    SessionDetail sessionDetail(long id) throws Exception;
    default Payment register(long session) throws Exception { return register(session, 1); }
    Payment register(long session, int quantity) throws Exception;
    Payment createCart(Map<Long,Integer> items,String key) throws Exception;
    Payment payment(long id,boolean goods,boolean refresh) throws Exception;
    Payment checkout(long id,boolean goods) throws Exception;
    List<Payment> orders(boolean goods) throws Exception;
    void logout() throws Exception;
    void clearSession();
}
