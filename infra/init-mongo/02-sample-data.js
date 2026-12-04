// Optional sample/test data for local development (safe to remove later).
// Idempotent: uses upsert on unique business keys so re-running never duplicates records.

const now = new Date();
const nextYear = new Date(now.getTime() + 365 * 24 * 60 * 60 * 1000);

// ---------------------------------------------------------------------------
// 1. Sample Platform Products & Company Subscriptions (subscriptiondb)
// ---------------------------------------------------------------------------
const subDb = db.getSiblingDB("subscriptiondb");

const sampleProducts = [
  {
    productCode: "COURSE",
    name: "Course Studio",
    description: "Full multi-module curriculum builder with video lectures and progress tracking.",
    monthlyPrice: NumberDecimal("49.00"),
    active: true
  },
  {
    productCode: "ONLINE_VIDEO",
    name: "Video Streaming",
    description: "Adaptive HD video hosting and signed-URL lesson playback.",
    monthlyPrice: NumberDecimal("29.00"),
    active: true
  },
  {
    productCode: "QUIZ_PRO",
    name: "Quiz & Exam Engine",
    description: "Timed MCQ assessments, automated grading, and pass/fail analytics.",
    monthlyPrice: NumberDecimal("19.00"),
    active: true
  },
  {
    productCode: "NOTES",
    name: "Study Notes Vault",
    description: "Downloadable revision sheets and curated reference guides.",
    monthlyPrice: NumberDecimal("15.00"),
    active: true
  }
];

for (const prod of sampleProducts) {
  subDb.products.updateOne(
    { productCode: prod.productCode },
    {
      $setOnInsert: {
        ...prod,
        createdAt: now,
        updatedAt: now
      }
    },
    { upsert: true }
  );
}

const sampleCompanySubs = [
  { companyId: NumberLong("1"), productCode: "COURSE" },
  { companyId: NumberLong("1"), productCode: "ONLINE_VIDEO" },
  { companyId: NumberLong("1"), productCode: "QUIZ_PRO" },
  { companyId: NumberLong("2"), productCode: "COURSE" },
  { companyId: NumberLong("2"), productCode: "QUIZ_PRO" }
];

for (const sub of sampleCompanySubs) {
  subDb.company_subscriptions.updateOne(
    { companyId: sub.companyId, productCode: sub.productCode },
    {
      $setOnInsert: {
        companyId: sub.companyId,
        productCode: sub.productCode,
        status: "ACTIVE",
        startDate: now,
        endDate: nextYear,
        createdAt: now,
        updatedAt: now
      }
    },
    { upsert: true }
  );
}

// ---------------------------------------------------------------------------
// 2. Sample Courses, Modules & Lessons (coursedb)
// ---------------------------------------------------------------------------
const courseDb = db.getSiblingDB("coursedb");

const sampleCourses = [
  {
    companyId: NumberLong("1"),
    name: "Full-Stack Microservices with Spring Boot",
    description: "Build resilient multi-tenant microservices with Eureka, API Gateway, RabbitMQ, and React.",
    price: NumberDecimal("79.00"),
    subscriptionPackage: "GOLD",
    status: "PUBLISHED",
    category: "Software Engineering",
    targetGroup: "Developers",
    tags: ["java", "spring-boot", "microservices"],
    batchIds: [],
    instructorIds: [],
    modules: [
      {
        moduleId: "mod-spring-1",
        title: "Module 1: Service Discovery & API Gateway",
        orderIndex: 1,
        lessons: [
          {
            lessonId: "les-spring-101",
            title: "Architecture Overview & Eureka Registry",
            type: "TEXT",
            durationMinutes: 15,
            preview: true,
            textContent: "Learn how backend services register with Eureka and route traffic through Spring Cloud Gateway."
          },
          {
            lessonId: "les-spring-102",
            title: "Hands-on: Gateway Routing & Circuit Breakers",
            type: "VIDEO",
            durationMinutes: 25,
            preview: true,
            textContent: "Walkthrough of RouteLocatorBuilder, Resilience4J circuit breakers, and correlation logging.",
            videoUrl: "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerBlazes.mp4"
          }
        ]
      },
      {
        moduleId: "mod-spring-2",
        title: "Module 2: Event-Driven Messaging",
        orderIndex: 2,
        lessons: [
          {
            lessonId: "les-spring-201",
            title: "Async Workflows with RabbitMQ",
            type: "TEXT",
            durationMinutes: 20,
            preview: false,
            textContent: "Publishing and consuming domain events reliably across services."
          }
        ]
      }
    ]
  },
  {
    companyId: NumberLong("2"),
    name: "Calculus & Analytical Geometry",
    description: "Master limits, derivatives, integrals, and real-world problem solving.",
    price: NumberDecimal("49.00"),
    subscriptionPackage: "SILVER",
    status: "PUBLISHED",
    category: "Mathematics",
    targetGroup: "High School & Undergrad",
    tags: ["calculus", "math"],
    batchIds: [],
    instructorIds: [],
    modules: [
      {
        moduleId: "mod-calc-1",
        title: "Module 1: Limits & Continuity",
        orderIndex: 1,
        lessons: [
          {
            lessonId: "les-calc-101",
            title: "Understanding Limits Intuitively",
            type: "VIDEO",
            durationMinutes: 18,
            preview: true,
            textContent: "Visualizing left-hand and right-hand limits with graphs.",
            videoUrl: "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerEscapes.mp4"
          },
          {
            lessonId: "les-calc-102",
            title: "Limit Laws & Continuity Practice",
            type: "TEXT",
            durationMinutes: 12,
            preview: false,
            textContent: "Worked examples on algebraic limit evaluation and removable discontinuities."
          }
        ]
      }
    ]
  }
];

for (const course of sampleCourses) {
  courseDb.courses.updateOne(
    { companyId: course.companyId, name: course.name },
    {
      $setOnInsert: {
        ...course,
        createdAt: now,
        updatedAt: now
      }
    },
    { upsert: true }
  );
}

// ---------------------------------------------------------------------------
// 3. Sample Resource Tools (resourcedb)
// ---------------------------------------------------------------------------
const resourceDb = db.getSiblingDB("resourcedb");

const sampleResources = [
  {
    companyId: NumberLong("1"),
    title: "Gurukul Study Notes",
    description: "Rich Markdown & live-preview study notes workspace for teachers and students.",
    toolType: "NOTES",
    productCode: "NOTES",
    subscriptionPackage: "SILVER",
    targetAudience: "ALL",
    price: NumberDecimal("15.00"),
    sellable: true,
    payload: {
      content: "<h2>Welcome to Gurukul Notes</h2><p>Use this workspace to organize lecture notes, formulas, and revision guides.</p><ul><li>Rich live formatting &amp; Markdown source mode</li><li>Available for both teachers and students</li></ul>"
    },
    createdBy: "system"
  },
  {
    companyId: NumberLong("2"),
    title: "Nalanda Study Notes",
    description: "Shared lecture notes and exam revision sheets for Nalanda Academy.",
    toolType: "NOTES",
    productCode: "NOTES",
    subscriptionPackage: "GOLD",
    targetAudience: "ALL",
    price: NumberDecimal("15.00"),
    sellable: true,
    payload: {
      content: "<h2>Nalanda Study Notes</h2><p>Create and share structured study notes with your cohort.</p>"
    },
    createdBy: "system"
  }
];

for (const res of sampleResources) {
  resourceDb.resource_tools.updateOne(
    { companyId: res.companyId, title: res.title },
    {
      $setOnInsert: {
        ...res,
        createdAt: now,
        updatedAt: now
      }
    },
    { upsert: true }
  );
}
