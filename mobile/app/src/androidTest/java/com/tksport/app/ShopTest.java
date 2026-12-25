package com.tksport.app;

import androidx.test.platform.app.InstrumentationRegistry;
import com.tksport.app.data.remote.ApiClient;
import com.tksport.app.data.repository.*;
import com.tksport.app.data.repository.ShopRepository.*;
import com.tksport.app.domain.repository.ApiException;
import org.json.*;
import org.junit.*;
import java.util.*;
import static org.junit.Assert.*;

public class ShopTest {
    static class Fake extends ApiClient {
        String method,path;
        int price=55000,available=3,center=2;
        @Override public String request(String verb,String route,JSONObject body,String key) {
            method=verb;path=route;
            if(route.equals("/api/auth/me"))return "{id:'11',selectedVenueId:'"+center+"'}";
            if(route.equals("/api/v1/store/products"))return "[{productId:5,name:'Ball',sku:'B5',category:'Sport',unitPriceVnd:"+price+",quantityOnHand:"+available+"}]";
            if(route.endsWith("my-goods-orders"))return "[{id:23,orderCode:'A',status:'Cart'}]";
            if(route.endsWith("/invoice"))return "{code:'INV-23',totalAmount:110000,lines:[{name:'Ball',quantity:2,unitPriceVnd:55000,subtotalVnd:110000}]}";
            return "{id:23,orderCode:'A',status:'Cart',canCancel:true}";
        }
    }

    @Test public void persistedCartIsScopedAndOnlySubmittedVersionClears(){
        var ctx=InstrumentationRegistry.getInstrumentation().getTargetContext();
        String scope="test_"+UUID.randomUUID();
        LocalCart first=new LocalCart(ctx,scope);
        first.set(5,2);
        String original=first.key();
        LocalCart restored=new LocalCart(ctx,scope);
        assertEquals(2,restored.count(5));
        assertEquals(original,restored.key());
        assertEquals(0,new LocalCart(ctx,scope+"_another").count(5));
        restored.set(5,3);
        assertNotEquals(original,restored.key());
        assertFalse(first.current(original));
        first.completed(original);
        assertEquals(3,new LocalCart(ctx,scope).count(5));
        restored.completed(restored.key());
        assertTrue(new LocalCart(ctx,scope).snapshot().isEmpty());
    }

    @Test public void checkoutRejectsChanges() throws Exception {
        Fake api=new Fake();
        ShopRepository repo=new ShopRepository(api);
        Catalog before=repo.catalog();
        var lines=Collections.singletonMap(5L,2);
        assertEquals("11_2",before.scope);
        assertEquals(110000,ShopRepository.total(before,lines));
        ShopRepository.validate(before,repo.catalog(),lines);
        api.price=70000;
        try {ShopRepository.validate(before,repo.catalog(),lines);fail();}catch(IllegalArgumentException expected){}
        api.price=55000;api.available=1;
        try {ShopRepository.validate(before,repo.catalog(),lines);fail();}catch(IllegalArgumentException expected){}
        api.available=3;api.center=1;
        try {ShopRepository.validate(before,repo.catalog(),lines);fail();}catch(IllegalArgumentException expected){}
        assertEquals("GET",api.method);
    }

    @Test public void actionsAndInvoiceUseBuyerRoutes() throws Exception {
        Fake api=new Fake();
        ShopRepository repo=new ShopRepository(api);
        assertEquals(23,repo.orders().getJSONObject(0).getLong("id"));
        String root="/api/v1/commerce/my-goods-orders/23";
        assertTrue(repo.order(23,Op.READ).getBoolean("canCancel"));
        assertEquals(root,api.path);
        Op[] ops={Op.PAY,Op.REFRESH,Op.CANCEL,Op.RECEIVE};
        String[] suffix={"/payment-instructions","/refresh","/cancel","/receive"};
        for(int i=0;i<ops.length;i++){
            repo.order(23,ops[i]);
            assertEquals(root+suffix[i],api.path);
            assertEquals("POST",api.method);
        }
        JSONObject invoice=repo.order(23,Op.INVOICE);
        assertEquals(root+"/invoice",api.path);
        assertEquals("GET",api.method);
        assertEquals(invoice.getLong("totalAmount"),invoice.getJSONArray("lines").getJSONObject(0).getLong("subtotalVnd"));
    }

    @Test public void paymentAndHandoverStates()throws Exception{
        JSONObject row=new JSONObject("{status:'Cart',paymentState:'Unpaid'}");
        assertEquals("Pending",ShopRepository.state(row));
        assertEquals("Paid",ShopRepository.state(row.put("paymentState","Paid")));
        assertEquals("Delivered",ShopRepository.state(row.put("handoverState","Delivered")));
        assertEquals("Received",ShopRepository.state(row.put("handoverState","Received")));
        assertEquals("NeedsReview",ShopRepository.state(row.put("paymentState","NeedsReview")));
        assertEquals("Cancelled",ShopRepository.state(row.put("status","Cancelled")));
    }

    @Test public void buyerDataRequiresAuthentication()throws Exception{
        Assume.assumeTrue("true".equals(InstrumentationRegistry.getArguments().getString("liveApi")));
        ShopRepository repo=new ShopRepository(new ApiClient());
        try {repo.orders();fail();}catch(ApiException error){assertEquals(401,error.status);}
    }

    @Test public void shopControlsInflate(){
        var i=InstrumentationRegistry.getInstrumentation();
        i.runOnMainSync(()->{
            var ctx=new androidx.appcompat.view.ContextThemeWrapper(i.getTargetContext(),R.style.Theme_TKSport);
            var root=android.view.LayoutInflater.from(ctx).inflate(R.layout.activity_main,null,false);
            for(int id:new int[]{R.id.shop_cart,R.id.shop_orders,R.id.store_search,R.id.store_category,R.id.product_list})assertNotNull(root.findViewById(id));
        });
    }
}