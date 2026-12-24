const fs=require('fs'), {execFileSync}=require('child_process')
const read=p=>fs.readFileSync(p,'utf8'), write=(p,x)=>fs.writeFileSync('delivery/'+p,x)
const config=file=>JSON.parse(execFileSync('docker',['compose','-f',file,'config','--no-interpolate','--no-path-resolution','--format','json'])).services
const base=config('docker-compose.yml'), s=config('docker-compose.demo.yml'),volumes={}
for(const key of ['minio','minio-init','kafka','elasticsearch','embedding','qdrant','ai-service','ai-service-sse']){
 const v=s[key]=base[key]
 if(['elasticsearch','embedding','qdrant','ai-service','ai-service-sse'].includes(key)) v.profiles=['ai']
}
for(const [key,v] of Object.entries(s)){
 for(const k of ['ports','container_name','networks','extra_hosts','build','env_file']) delete v[k]
 for(const m of v.volumes||[]){
  if(m.type==='bind'){
   fs.mkdirSync('delivery/init',{recursive:true})
   fs.copyFileSync(m.source,'delivery/init/'+m.target.split('/').pop())
   m.source='./init/'+m.target.split('/').pop()
  }else{
   m.source ||= key+m.target.replaceAll('/','-')
   volumes[m.source]={}
  }
 }
}
const embeddingBase=s.embedding.image
s.embedding.image='aitutor-demo-model:1'
delete s.embedding.volumes
delete volumes['hf-cache']
s.embedding.environment.HF_HUB_OFFLINE='1'
s.elasticsearch.environment.ES_JAVA_OPTS='-Xms256m -Xmx256m'
s.kafka.environment.KAFKA_HEAP_OPTS='-Xms128m -Xmx256m'
const jwt='${JWT_SECRET:?set JWT_SECRET}', token='${INTERNAL_TOKEN:?set INTERNAL_TOKEN}'
for(const k of ['ai-service','ai-service-sse']) s[k].image='aitutor-demo-ai:1'
Object.assign(s['ai-service'].environment,{AITUTOR_JAVA_INTERNAL_BASE_URL:'http://backend:8080',
      AITUTOR_INTERNAL_TOKEN:token,
      ROLE:'ingest'})
Object.assign(s['ai-service-sse'].environment,{JAVA_BASE_URL:'http://backend:8080',
      JWT_SECRET:jwt,
      INTERNAL_TOKEN:token,
      LLM_API_KEY:'',
      ROLE:'sse'})
for(const key of ['backend','backend2']){
 s[key]={image:'aitutor-demo-java:1',depends_on:Object.fromEntries(['mysql','mongo','redis','kafka','minio-init'].map(k=>[k,{condition:k==='minio-init'?'service_completed_successfully':'service_healthy'}])),
 environment:{
      SPRING_PROFILES_ACTIVE:'container',
      SPRING_DATASOURCE_URL:'jdbc:mysql://mysql:3306/ai_tutor?allowPublicKeyRetrieval=true&useSSL=false&characterEncoding=UTF-8&connectionCollation=utf8mb4_general_ci',
      SPRING_DATASOURCE_USERNAME:'aitutor_demo',
      SPRING_DATASOURCE_PASSWORD:'aitutor-demo-local',
      SPRING_MONGODB_URI:'mongodb://aitutor_demo:aitutor-demo-local@mongo:27017/ai_tutor?authSource=admin',
      SPRING_DATA_REDIS_HOST:'redis',
      SPRING_DATA_REDIS_PORT:'6379',
      KAFKA_BOOTSTRAP_SERVERS:'kafka:29092',
      MINIO_ENDPOINT:'http://minio:9000',
      SMS_PROVIDER:'mock',
      JWT_SECRET:jwt,
      INTERNAL_TOKEN:token,
      AITUTOR_COURSE_SEARCH_ENDPOINT:'http://elasticsearch:9200',
      AITUTOR_COURSE_SEARCH_EMBEDDING_ENDPOINT:'http://embedding:7997',
      AITUTOR_KNOWLEDGE_AI_SERVICE_URL:'http://ai-service:8000',
      AITUTOR_SCHEDULING_ENABLED:String(key==='backend'),
      CORS_ALLOW_ORIGINS:'http://localhost:18090,http://127.0.0.1:18090',
      TZ:'Asia/Shanghai'},
 healthcheck:{test:['CMD-SHELL','nc -z 127.0.0.1 8080'],interval:'5s',timeout:'4s',retries:40}}
}
s.mysql.ports=['127.0.0.1:13307:3306']
s.nginx={image:'aitutor-demo-web:1',ports:['127.0.0.1:18090:80'],depends_on:{backend:{condition:'service_healthy'},backend2:{condition:'service_healthy'}}}
write('html/default.conf',read('nginx/nginx.conf').replace(/^#[^\n]*\n/gm,'').replace('server {',`upstream applications {
    zone applications 64k;
    resolver 127.0.0.11 valid=5s;
    server backend:8080 resolve;
    server backend2:8080 resolve;
}
server {
    add_header X-Backend $upstream_addr always;`).replace(/set \$(backend|ws)_upstream backend:8080;/g,'').replace(/http:\/\/\$(backend|ws)_upstream/g,'http://applications').replace('ai-service:8000','ai-service-sse:8000'))
write('html/Dockerfile','FROM nginx:1.28-alpine\nCOPY default.conf /etc/nginx/conf.d/default.conf\nCOPY assets /usr/share/nginx/html/assets\nCOPY *.svg *.txt index.html /usr/share/nginx/html/\n')
write('model/Dockerfile','FROM '+embeddingBase+'\nADD model.tar /app/.cache/huggingface/\n')

write('build/target/Dockerfile','FROM eclipse-temurin:17-jre-alpine\nWORKDIR /app\nCOPY *.jar app.jar\nENTRYPOINT ["java","-Xmx288m","-XX:ActiveProcessorCount=2","-jar","app.jar"]\n')
write('ai.Dockerfile','FROM aitutor-ai-service:local\nCOPY --chown=app:app ingest ./ingest\nCOPY --chown=app:app app ./app\n')
s.storage={image:s.nginx.image,ports:['127.0.0.1:19000:19000'],networks:{default:{aliases:['minio.localhost']}},volumes:['./storage.conf:/etc/nginx/conf.d/default.conf:ro'],depends_on:['minio']}
for(const key of ['backend','backend2']){
 s[key].environment.MINIO_ENDPOINT='http://minio.localhost:19000'
 s[key].depends_on.storage={condition:'service_started'}
}
write('compose.yaml',JSON.stringify({services:s,volumes},null,2))
