package com.tksport.app.presentation.home;

import android.content.Context;
import android.graphics.Bitmap;
import android.net.Uri;
import androidx.test.platform.app.InstrumentationRegistry;
import com.google.zxing.*;
import com.google.zxing.common.BitMatrix;
import java.io.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class RefereeQrTest {
    @Test public void qrFromImage()throws Exception{
        Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        File file=File.createTempFile("referee-test",".png",context.getCacheDir());
        try{
            String code="TK-TEST-123";
            BitMatrix qr=new MultiFormatWriter().encode(code,BarcodeFormat.QR_CODE,256,256);
            Bitmap image=Bitmap.createBitmap(256,256,Bitmap.Config.ARGB_8888);
            for(int y=0;y<256;y++)for(int x=0;x<256;x++)image.setPixel(x,y,qr.get(x,y)?0xff000000:0xffffffff);
            try(FileOutputStream out=new FileOutputStream(file)){image.compress(Bitmap.CompressFormat.PNG,100,out);}
            assertEquals(code,RefereeScanActivity.decode(context.getContentResolver(),Uri.fromFile(file)));
        }finally{file.delete();}
    }
}
