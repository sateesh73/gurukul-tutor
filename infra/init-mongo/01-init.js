// Initial MongoDB databases and least-privilege per-service users.
// Mounted read-only at /docker-entrypoint-initdb.d in gurukul-mongodb.

const courseDb = db.getSiblingDB("coursedb");
courseDb.createUser({
  user: process.env.COURSE_MONGO_USER || "courseuser",
  pwd: process.env.COURSE_MONGO_PASSWORD || "coursepass",
  roles: [{ role: "readWrite", db: "coursedb" }]
});

const subscriptionDb = db.getSiblingDB("subscriptiondb");
subscriptionDb.createUser({
  user: process.env.SUBSCRIPTION_MONGO_USER || "subscriptionuser",
  pwd: process.env.SUBSCRIPTION_MONGO_PASSWORD || "subscriptionpass",
  roles: [{ role: "readWrite", db: "subscriptiondb" }]
});

const quizDb = db.getSiblingDB("quizdb");
quizDb.createUser({
  user: process.env.QUIZ_MONGO_USER || "quizuser",
  pwd: process.env.QUIZ_MONGO_PASSWORD || "quizpass",
  roles: [{ role: "readWrite", db: "quizdb" }]
});

const resourceDb = db.getSiblingDB("resourcedb");
resourceDb.createUser({
  user: process.env.RESOURCE_MONGO_USER || "resourceuser",
  pwd: process.env.RESOURCE_MONGO_PASSWORD || "resourcepass",
  roles: [{ role: "readWrite", db: "resourcedb" }]
});
