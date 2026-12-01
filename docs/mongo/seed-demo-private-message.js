const demoDb = db.getSiblingDB('ai_tutor');
const [conversationId, senderId, receiverId, lastMessageId, unixTime, contentBase64] =
  process.env.DEMO_MESSAGE.split('|');
const messageId = NumberLong(lastMessageId);

demoDb.private_message.insertOne({
  _id: messageId,
  conversationId: NumberLong(conversationId),
  senderId: NumberLong(senderId),
  receiverId: NumberLong(receiverId),
  seq: NumberLong('1'),
  clientMsgId: 'demo-cs101-message-1',
  msgType: 1,
  content: Buffer.from(contentBase64, 'base64').toString('utf8'),
  recallStatus: 0,
  reportStatus: 0,
  createTime: new Date(Number(unixTime) * 1000)
});

const counter = demoDb.message_counter.updateOne(
  { _id: 'private_message' },
  { $max: { currentId: messageId } }
);
if (counter.matchedCount !== 1) {
  throw new Error('Private message counter was not initialized');
}
