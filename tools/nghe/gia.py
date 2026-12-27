import numpy as np, onnx
from onnx import helper as h, TensorProto as T, numpy_helper as nh
# giả làm WhisperSeg: to tiếng -> logit cao. [1,80,3000] -> [1,1500]
g=h.make_graph([h.make_node('ReduceMean',['input_features'],['m'],axes=[1],keepdims=1),h.make_node('AveragePool',['m'],['p'],kernel_shape=[2],strides=[2]),
 h.make_node('Squeeze',['p','ax'],['q']),h.make_node('Sub',['q','c'],['r']),h.make_node('Mul',['r','k'],['logits'])],'g',
 [h.make_tensor_value_info('input_features',T.FLOAT,[1,80,3000])],[h.make_tensor_value_info('logits',T.FLOAT,[1,1500])],
 [nh.from_array(np.array([1],np.int64),'ax'),nh.from_array(np.float32(0.0),'c'),nh.from_array(np.float32(12),'k')])
m=h.make_model(g,opset_imports=[h.make_opsetid('',13)]); m.ir_version=8; onnx.checker.check_model(m); onnx.save(m,'fake.onnx')
# tiếng thử: nhiễu nhỏ + 'câu' là tiếng ồn to có điều biến
r=np.random.default_rng(1); sr=16000; n=sr*140; x=r.normal(0,1e-4,n)
seg=[(1.0,2.2),(5.0,7.5),(9.6,12.0),(20,21),(28.9,31.4),(40,58.5),(60,60.1),(62,62.5),(62.7,64),(90,91),(138.5,140)]
for a,b in seg:
    i,j=int(a*sr),int(b*sr); x[i:j]+=r.normal(0,.1,j-i)
x.astype('<f4').tofile('x.f32')
y=(np.sin(np.arange(sr*17)*.05)*.3+r.normal(0,.02,sr*17)).astype('<f4'); y.tofile('y.f32')
from transformers import WhisperFeatureExtractor
f=WhisperFeatureExtractor(feature_size=80)
f(y,sampling_rate=sr,return_tensors='np').input_features[0].astype('<f4').tofile('y.mel')
