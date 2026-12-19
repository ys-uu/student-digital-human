// Run with node scripts/seed-chat-demo.mjs against the local Docker demo stack.
// The student and course IDs below belong to this demo dataset only.
import { execFileSync } from 'node:child_process'
import { randomUUID } from 'node:crypto'
import assert from 'node:assert/strict'

const lessons = [
  [7, '数据结构', '栈与队列', '栈和队列的出入顺序有什么区别？', [
    '栈遵循后进先出，入栈和出栈都发生在栈顶。依次压入 A、B、C 后连续弹出三次，顺序是 C、B、A。撤销编辑时，最近一次操作最先被撤销。',
    '队列遵循先进先出，队尾入队、队头出队。A、B、C 依次排队后，出队顺序仍为 A、B、C。广度优先搜索用队列逐层处理顶点。'
  ]],
  [7, '数据结构', '二分查找', '二分查找为什么要求数组有序？', [
    '二分查找依赖有序数组。若升序数组中间元素小于目标值，则中点及左侧所有元素都更小，可以一次排除。无序数组不满足这个推断。',
    '闭区间二分查找从 left=0、right=n-1 开始。中点偏小就令 left=mid+1，偏大就令 right=mid-1。left 大于 right 时查找失败。每轮候选范围约减半，时间复杂度为 O(log n)。'
  ]],
  [8, '大学英语', '现在完成时', '现在完成时和一般过去时怎么区分？', [
    '现在完成时用 have 或 has 加过去分词，描述过去事件与现在的联系。I have lost my key. 表示钥匙丢了，现在可能还没找到。一般过去时可以明确指出过去的时间，如 I lost my key yesterday.',
    '现在完成时中，since 后接起点，for 后接时长。I have lived here since 2020. 强调从 2020 年开始。I have lived here for three years. 表示居住已满三年。'
  ]],
  [8, '大学英语', '定语从句', '定语从句中 who 和 which 如何选？', [
    '定语从句修饰前面的先行词。关系代词 who 通常指人，which 通常指物。The student who asked the question is my friend. 这里 who 在从句中作主语。',
    '在限制性定语从句中，关系代词作宾语时常可省略。The book I borrowed is useful. 等同于 The book that I borrowed is useful. 作主语的关系代词不能这样省略。'
  ]],
  [9, '高等数学', '导数与切线', '如何用导数求切线方程？', [
    '导数表示函数在某点的瞬时变化率。若函数在 a 点可导，曲线在该点的切线斜率是 f′(a)，切线方程为 y=f(a)+f′(a)(x-a)。',
    '例题：求 y=x² 在 x=2 处的切线。函数值为 4，导函数为 2x，代入 2 得斜率 4。用点斜式写出 y-4=4(x-2)，化简得 y=4x-4。'
  ]],
  [9, '高等数学', '定积分', '定积分和几何面积有什么区别？', [
    '定积分表示带符号的面积。曲线在横轴下方的部分贡献负值。计算几何面积时要对函数取绝对值，或在变号点处分段后分别取面积。',
    '在区间 [-1,1] 上，函数 f(x)=x 的定积分为 0，因为左右两侧贡献相反。两个直角三角形的面积各为 1/2，所以几何面积之和是 1。'
  ]]
]

function sql(input) {
  return execFileSync('docker', ['exec', '-i', 'aitutor-mysql', 'sh', '-c',
    'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql --default-character-set=utf8mb4 -BN ai_tutor'],
  { input, encoding: 'utf8' }).trim()
}
const quote = s => "_utf8mb4 0x" + Buffer.from(s).toString('hex')
const collection = 'http://127.0.0.1:6333/collections/knowledge_chunks'
async function json(url, method, body) {
  const res = await fetch(url, { method, headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(body), signal: AbortSignal.timeout(60000) })
  if (!res.ok) throw Error(await res.text())
  return res.json()
}
const courses = [...new Map(lessons.map(([id, name]) => [id, name]))]
for (const [id, name] of courses) {
  assert.equal(sql(`SELECT count(*) FROM course c JOIN class_member m ON m.class_id=c.class_id
    WHERE c.id=${id} AND c.course_name=${quote(name)} AND c.is_deleted=0 AND c.status=1
    AND m.user_id=8 AND m.member_type=1 AND m.is_deleted=0`), '1', 'Unexpected demo course or membership')
}
const input = lessons.flatMap(([, , , question, parts]) => [...parts, question])
const { data } = await json('http://127.0.0.1:8081/embeddings', 'POST',
  { model: 'BAAI/bge-small-zh-v1.5', input })
const vectors = data.sort((a,b) => a.index-b.index).map(x => x.embedding)
assert.equal(vectors.length, input.length)
assert(vectors.every(v => v.length === 512))
const info = await fetch(collection)
if (info.status === 404) {
  await json(collection, 'PUT', { vectors: {size: 512, distance: 'Cosine'} })
  for (const [field_name, field_schema] of Object.entries({
    kb_id: 'keyword', document_id: 'integer', is_deleted: 'bool', course_id: 'integer'
  })) await json(collection + '/index?wait=true', 'PUT', {field_name, field_schema})
} else {
  assert.equal((await info.json()).result.config.params.vectors.size, 512)
}

// Keep elective IDs separate from formal teaching assignments. Never reactivate a dropped course.
sql(`INSERT INTO student_custom_course_action(student_id,course_id,reaction_type,active)
  SELECT 8,t.id,'SELECT',1 FROM teacher_custom_course t WHERE published_at IS NOT NULL
  AND ((t.id=1 AND t.course_name='Python 数据分析入门') OR (t.id=2 AND t.course_name='大学写作与论证'))
  AND NOT EXISTS (SELECT 1 FROM student_custom_course_action a
    WHERE a.student_id=8 AND a.course_id=t.id AND a.reaction_type='SELECT');`)
for (const [id, name] of courses) {
  sql(`INSERT INTO knowledge_base(kb_name,description,owner_id,visibility,course_id)
    SELECT ${quote(name+'课程知识库')},'课堂复习示例讲义',teacher_id,3,id FROM course WHERE id=${id}
    AND NOT EXISTS (SELECT 1 FROM knowledge_base WHERE course_id=${id} AND visibility=3 AND is_deleted=0);`)
}
for (const [i, [course, name, title, question, parts]] of lessons.entries()) {
  const file = quote('示例讲义-' + title + '.md')
  const kb = Number(sql(`SELECT MIN(id) FROM knowledge_base WHERE course_id=${course}
    AND visibility=3 AND status=1 AND is_deleted=0`))
  assert(kb > 0, 'No enabled course library')
  const doc = Number(sql(`START TRANSACTION;
    INSERT INTO knowledge_document(course_id,kb_id,doc_name,file_type,file_size,uploader_id,ingest_status)
    SELECT ${course},id,${file},'md',${Buffer.byteLength(parts.join('\n\n'))},owner_id,1
    FROM knowledge_base WHERE id=${kb} AND NOT EXISTS
      (SELECT 1 FROM knowledge_document WHERE kb_id=${kb} AND doc_name=${file} AND is_deleted=0);
    SELECT id FROM knowledge_document WHERE kb_id=${kb} AND course_id=${course}
      AND doc_name=${file} AND is_deleted=0;
    COMMIT;`))
  assert(Number.isSafeInteger(doc) && doc > 0)
  const points = parts.map((content, index) => {
    const existing = sql(`SELECT vector_id FROM knowledge_chunk WHERE document_id=${doc}
      AND chunk_index=${index} AND content=${quote(content)} AND is_deleted=0`)
    return {id: existing || randomUUID(), vector: vectors[i*3+index], payload: {
      kb_id: String(kb), course_id: course, document_id: doc, chunk_index: index,
      content, content_summary: title+' · '+content.split('。')[0], is_deleted: false
    }}
  })
  assert.equal(Number(sql(`SELECT COUNT(*) FROM knowledge_chunk WHERE document_id=${doc} AND is_deleted=0`)),
    Number(sql(`SELECT COUNT(*) FROM knowledge_chunk WHERE document_id=${doc} AND is_deleted=0
      AND vector_id IN (${points.map(p=>quote(p.id)).join(',')})`)), 'Existing document differs from demo')
  await json(collection+'/points?wait=true', 'PUT', {points})
  sql(`START TRANSACTION;
    ${points.map(({id, payload:p}) => `INSERT INTO knowledge_chunk
      (document_id,course_id,chunk_index,content,content_summary,vector_id)
      SELECT ${doc},${course},${p.chunk_index},${quote(p.content)},${quote(p.content_summary)},${quote(id)}
      WHERE NOT EXISTS (SELECT 1 FROM knowledge_chunk WHERE vector_id=${quote(id)});`).join('\n')}
    UPDATE knowledge_document SET ingest_status=2 WHERE id=${doc} AND ingest_status=1;
    UPDATE knowledge_base SET doc_count=(SELECT COUNT(*) FROM knowledge_document
      WHERE kb_id=${kb} AND is_deleted=0) WHERE id=${kb};
    COMMIT;`)
  const {result} = await json(collection+'/points/search', 'POST', {
    vector: vectors[i*3+2], limit: 3, score_threshold: 0.5, with_payload: true,
    filter: {must: [{key:'kb_id',match:{value:String(kb)}},{key:'is_deleted',match:{value:false}}]}
  })
  console.log(name, question, result.map(r=>[r.payload.document_id, r.score.toFixed(3)]))
  assert(result.some(r=>r.payload.document_id===doc), 'Expected document missing from top 3')
}
