package com.tksport.app.data.repository;

import com.tksport.app.data.remote.ApiClient;
import com.tksport.app.domain.model.ApiModels.Card;
import org.json.*;
import java.util.*;

public final class ShopRepository {
    private static final String ROOT="/api/v1/commerce/my-goods-orders";
    private final ApiClient api;
    public ShopRepository(ApiClient api){this.api=api;}

    public static final class Catalog {
        public final String scope;
        public final Map<Long,Card> products=new LinkedHashMap<>();
        public Catalog(String scope){this.scope=scope;}
    }

    public Catalog catalog() throws Exception {
        JSONObject me=new JSONObject(api.request("GET","/api/auth/me",null,null));
        long user=me.getLong("id"),center=me.optLong("selectedVenueId",me.optLong("venueId"));
        if(user<=0||me.optBoolean("centerRequired"))throw new IllegalStateException("Chọn cơ sở trước khi mua hàng.");
        Catalog result=new Catalog(user+"_"+center);
        JSONArray rows=new JSONArray(api.request("GET","/api/v1/store/products",null,null));
        for(int i=0;i<rows.length();i++){
            JSONObject p=rows.getJSONObject(i);
            long id=p.getLong("productId");
            result.products.put(id,new Card(id,p.getString("name"),p.isNull("category")?"":p.optString("category"),
                    p.optString("sku"),p.getLong("unitPriceVnd"),p.getInt("quantityOnHand"),"",false));
        }
        return result;
    }

    public static long total(Catalog catalog,Map<Long,Integer> quantities){
        long sum=0;
        for(Map.Entry<Long,Integer> line:quantities.entrySet()){
            Card product=catalog.products.get(line.getKey());
            int n=line.getValue();
            if(product==null||n<=0||n>Math.min(Short.MAX_VALUE,product.available))
                throw new IllegalArgumentException("Số lượng vượt tồn kho hoặc sản phẩm đã ngừng bán.");
            sum+=n*product.price;
            if(sum>Integer.MAX_VALUE)throw new IllegalArgumentException("Tổng tiền vượt giới hạn đơn hàng.");
        }
        return sum;
    }

    public static void validate(Catalog before,Catalog current,Map<Long,Integer> quantities) {
        if(!before.scope.equals(current.scope)||quantities.isEmpty())
            throw new IllegalArgumentException("Giỏ hàng đã thay đổi. Hãy tải lại.");
        total(current,quantities);
        for(Long id:quantities.keySet()) if(before.products.get(id).price!=current.products.get(id).price)
            throw new IllegalArgumentException("Giá đã thay đổi. Hãy tải lại và kiểm tra giỏ hàng.");
    }

    public JSONArray orders() throws Exception {return new JSONArray(api.request("GET",ROOT,null,null));}
    public enum Op {
        READ(""), INVOICE("/invoice"), PAY("/payment-instructions"), REFRESH("/refresh"), CANCEL("/cancel"), RECEIVE("/receive");
        final String path;
        Op(String path){this.path=path;}
    }
    public JSONObject order(long id,Op op) throws Exception {
        if(id<=0)throw new IllegalArgumentException("Thiếu mã đơn hàng.");
        return new JSONObject(api.request(op==Op.READ||op==Op.INVOICE?"GET":"POST",ROOT+"/"+id+op.path,null,null));
    }

    public static String state(JSONObject order) {
        for(String field:new String[]{"status","paymentState"}) {
            String code=order.optString(field);
            if(Arrays.asList("Expired","Failed","Cancelled","NeedsReview").contains(code))return code;
        }
        String handover=order.optString("handoverState");
        if("Received".equals(handover)||"Delivered".equals(handover))return handover;
        return "Paid".equals(order.optString("paymentState"))?"Paid":"Pending";
    }
}
