package com.tksport.app.presentation.home;

import android.Manifest;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.hardware.Camera;
import android.net.Uri;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import androidx.appcompat.app.AppCompatActivity;
import com.google.zxing.*;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeReader;
import com.tksport.app.di.AppContainer;
import java.io.InputStream;

@SuppressWarnings("deprecation")
public final class RefereeScanActivity extends AppCompatActivity implements SurfaceHolder.Callback {
    private Camera camera;
    private SurfaceView preview;
    private boolean resumed,ready;

    static String decode(ContentResolver resolver,Uri uri)throws Exception{
        BitmapFactory.Options opts=new BitmapFactory.Options();opts.inJustDecodeBounds=true;
        try(InputStream in=resolver.openInputStream(uri)){BitmapFactory.decodeStream(in,null,opts);}
        opts.inJustDecodeBounds=false;opts.inSampleSize=1;
        while(Math.max(opts.outWidth,opts.outHeight)/opts.inSampleSize>2000)opts.inSampleSize*=2;
        Bitmap image;
        try(InputStream in=resolver.openInputStream(uri)){image=BitmapFactory.decodeStream(in,null,opts);}
        if(image==null)throw new IllegalArgumentException("Không đọc được ảnh.");
        int w=image.getWidth(),h=image.getHeight();
        int[] pixels=new int[w*h];image.getPixels(pixels,0,w,0,0,w,h);image.recycle();
        try{return readQr(new RGBLuminanceSource(w,h,pixels));}
        catch(ReaderException e){throw new IllegalArgumentException("Không tìm thấy mã QR trong ảnh.");}
    }
    private static String readQr(LuminanceSource source)throws ReaderException{
        return new QRCodeReader().decode(new BinaryBitmap(new HybridBinarizer(source))).getText();
    }
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        LinearLayout box=new LinearLayout(this);box.setOrientation(LinearLayout.VERTICAL);
        preview=new SurfaceView(this);box.addView(preview,new LinearLayout.LayoutParams(-1,0,1));
        Button cancel=new Button(this);cancel.setText("Hủy quét mã QR");cancel.setOnClickListener(v->finish());
        box.addView(cancel,-1,-2);setContentView(box);
        preview.getHolder().addCallback(this);
        if(checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.CAMERA},1);
    }
    @Override public void onRequestPermissionsResult(int id,String[] names,int[] results){
        super.onRequestPermissionsResult(id,names,results);
        if(results.length==0||results[0]!=PackageManager.PERMISSION_GRANTED){unavailable();return;}
        start();
    }
    private void unavailable(){
        Toast.makeText(this,"Không mở được camera. Hãy chọn ảnh QR hoặc nhập mã vé.",Toast.LENGTH_LONG).show();finish();
    }
    @Override public void surfaceCreated(SurfaceHolder h){ready=true;start();}
    @Override public void surfaceChanged(SurfaceHolder h,int f,int w,int height){}
    @Override public void surfaceDestroyed(SurfaceHolder h){ready=false;stop();}
    @Override protected void onPause(){resumed=false;stop();super.onPause();}
    @Override protected void onResume(){super.onResume();resumed=true;start();}
    private void stop(){
        if(camera!=null){camera.setOneShotPreviewCallback(null);camera.release();camera=null;}
    }
    private void start(){
        if(!ready||!resumed||camera!=null||checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED)return;
        try{
            int index=0;Camera.CameraInfo info=new Camera.CameraInfo();
            for(;index<Camera.getNumberOfCameras();index++){
                Camera.getCameraInfo(index,info);if(info.facing==Camera.CameraInfo.CAMERA_FACING_BACK)break;
            }
            camera=Camera.open(index);
            camera.setDisplayOrientation((info.orientation+360-getWindowManager().getDefaultDisplay().getRotation()*90)%360);
            Camera.Parameters params=camera.getParameters();
            if(params.getSupportedFocusModes().contains(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE))
                params.setFocusMode(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE);
            camera.setParameters(params);camera.setPreviewDisplay(preview.getHolder());camera.startPreview();
            camera.setOneShotPreviewCallback(this::frame);
        }catch(Exception error){stop();unavailable();}
    }
    private void frame(byte[] bytes,Camera source){
        if(camera!=source)return;
        Camera.Size size=source.getParameters().getPreviewSize();
        AppContainer.IMAGES.execute(()->{
            try{
                String value=readQr(new PlanarYUVLuminanceSource(bytes,size.width,size.height,0,0,size.width,size.height,false));
                runOnUiThread(()->{if(camera==source){setResult(RESULT_OK,new Intent().putExtra("code",value));finish();}});
            }catch(Exception ignored){
                runOnUiThread(()->{if(camera==source)camera.setOneShotPreviewCallback(this::frame);});
            }
        });
    }
}
