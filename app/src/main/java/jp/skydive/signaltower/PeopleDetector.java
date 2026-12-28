package jp.skydive.signaltower;

import android.content.Context;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.tensorflow.lite.DataType;
import org.tensorflow.lite.Interpreter;
import org.tensorflow.lite.Tensor;

/** CPU-only EfficientDet-Lite0 with the official COCO post-processing model. */
final class PeopleDetector implements AutoCloseable {
    static final String ASSET="efficientdet_lite0_detection_metadata_1.tflite";
    private static final int SIZE=320;
    private final Interpreter interpreter;
    private final ByteBuffer input=ByteBuffer.allocateDirect(SIZE*SIZE*3).order(ByteOrder.nativeOrder());

    PeopleDetector(Context context)throws IOException{
        byte[] bytes;
        try(InputStream stream=context.getAssets().open(ASSET);ByteArrayOutputStream data=new ByteArrayOutputStream()){
            byte[] block=new byte[32768];int read;while((read=stream.read(block))!=-1)data.write(block,0,read);bytes=data.toByteArray();
        }
        ByteBuffer model=ByteBuffer.allocateDirect(bytes.length).order(ByteOrder.nativeOrder());model.put(bytes).rewind();
        interpreter=new Interpreter(model,new Interpreter.Options().setNumThreads(2));
        try{
            if(interpreter.getInputTensorCount()!=1||interpreter.getOutputTensorCount()!=4
                ||interpreter.getInputTensor(0).dataType()!=DataType.UINT8
                ||!Arrays.equals(interpreter.getInputTensor(0).shape(),new int[]{1,SIZE,SIZE,3}))throw new IllegalStateException("Unexpected person detector model");
            interpreter.allocateTensors();
        }catch(RuntimeException exception){interpreter.close();throw exception;}
    }

    List<PeopleCounter.Person> detect(byte[] nv21,int width,int height,int orientation,float[] crop){
        PeopleFrame frame=new PeopleFrame(width,height,orientation,SIZE,crop);frame.rgb(nv21,input);
        interpreter.runForMultipleInputsOutputs(new Object[]{input},Collections.emptyMap());
        // The fixed model's metadata declares output order: location, category, score, number of detections.
        FloatBuffer boxes=output(0),categories=output(1),scores=output(2),number=output(3);
        if(number.remaining()!=1||boxes.remaining()%4!=0||boxes.remaining()/4!=categories.remaining()
            ||categories.remaining()!=scores.remaining())throw new IllegalStateException("Unexpected person detector output");
        int count=Math.max(0,Math.min(categories.remaining(),Math.round(number.get(0))));
        List<PeopleCounter.Person> candidates=new ArrayList<>();
        for(int i=0;i<count;i++){
            // The downloaded model's labelmap starts with the COCO class 'person' (index 0).
            if(Math.round(categories.get(i))!=0||scores.get(i)<PeopleCounter.MIN_SCORE)continue;
            int j=i*4;candidates.add(frame.unpad(boxes.get(j),boxes.get(j+1),boxes.get(j+2),boxes.get(j+3),scores.get(i)));
        }
        return PeopleCounter.suppressDuplicates(candidates);
    }

    private FloatBuffer output(int index){
        Tensor tensor=interpreter.getOutputTensor(index);
        if(tensor.dataType()!=DataType.FLOAT32)throw new IllegalStateException("Unexpected output data type");
        return tensor.asReadOnlyBuffer().order(ByteOrder.nativeOrder()).asFloatBuffer();
    }

    @Override public void close(){interpreter.close();}
}
