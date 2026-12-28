package jp.skydive.signaltower;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

/** Scalable illustration of the actual lamp order and an exact notification condition. */
final class SignalTowerView extends View {
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final String[] colors;
    private int[] states;

    SignalTowerView(Context context,String[] colors,int[] states){
        super(context);this.colors=colors.clone();setStates(states);
    }

    void setStates(int[] values){
        states=values.clone();setContentDescription("信号灯の通知条件、"+Detector.label(Detector.combine(states),colors));invalidate();
    }

    @Override protected void onDraw(Canvas canvas){
        super.onDraw(canvas);
        float w=getWidth(),h=getHeight();if(w<=0||h<=0)return;
        float padding=Math.min(w*.11f,h*.045f),foot=h*.075f;
        float bodyWidth=Math.min(w*.76f,(h-foot-padding*2)/colors.length*2.3f);
        float left=(w-bodyWidth)/2,right=left+bodyWidth,top=padding,bottom=h-foot-padding;
        RectF housing=new RectF(left,top,right,bottom);
        float corner=Math.min(bodyWidth*.12f,padding*1.5f);
        fill(canvas,housing,corner,0xff183544);
        float gap=Math.min(bodyWidth*.07f,(bottom-top)*.05f);
        float lensHeight=(bottom-top-gap*(colors.length+1))/colors.length;
        for(int i=0;i<colors.length;i++){
            float y=top+gap+(lensHeight+gap)*i;
            RectF lens=new RectF(left+gap,y,right-gap,y+lensHeight);
            int color=Color.parseColor(Detector.colorHex(colors[i]));
            float radius=Math.min(corner,lens.height()*.19f);
            fill(canvas,lens,radius,states[i]==Detector.OFF?0xffe0e7eb:color);
            if(states[i]==Detector.BLINK){
                Path mask=new Path();mask.addRoundRect(lens,radius,radius,Path.Direction.CW);
                canvas.save();canvas.clipPath(mask);
                paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(Math.max(2,lensHeight*.17f));
                paint.setColor(color==Color.WHITE?0xff64748b:Color.WHITE);
                for(float x=lens.left-lens.height();x<lens.right;x+=lensHeight*.5f)canvas.drawLine(x,lens.bottom,x+lens.height(),lens.top,paint);
                canvas.restore();
            }
            paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(Math.max(1.5f,lensHeight*.08f));paint.setColor(color==Color.WHITE?0xffa7bac5:color);
            canvas.drawRoundRect(lens,radius,radius,paint);
        }
        fill(canvas,new RectF(w*.46f,bottom,w*.54f,h-padding),corner,0xff183544);
        fill(canvas,new RectF(w*.25f,h-padding-foot*.45f,w*.75f,h-padding+foot*.15f),corner,0xff183544);
    }

    private void fill(Canvas canvas,RectF bounds,float radius,int color){
        paint.setStyle(Paint.Style.FILL);paint.setColor(color);canvas.drawRoundRect(bounds,radius,radius,paint);
    }
}
