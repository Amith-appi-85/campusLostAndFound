/**
 * Firebase Cloud Functions for Campus Lost & Found AI Features
 *
 * 1. onFoundItemCreated — Firestore trigger for smart matching via Gemini
 * 2. moderateItem — HTTPS callable for spam/duplicate detection via Gemini
 *
 * Setup:
 *   firebase functions:config:set gemini.apikey="YOUR_GEMINI_API_KEY"
 *   cd functions && npm install && cd .. && firebase deploy --only functions
 */

const functions = require("firebase-functions");
const admin = require("firebase-admin");
const { GoogleGenerativeAI } = require("@google/generative-ai");

admin.initializeApp();
const db = admin.firestore();

// ---------------------------------------------------------------------------
// Helper: Initialize Gemini with API key from environment variables
// ---------------------------------------------------------------------------
function getGeminiModel() {
  const apiKey = process.env.GEMINI_API_KEY;
  if (!apiKey) {
    throw new functions.https.HttpsError(
      "failed-precondition",
      "Gemini API key not configured. Ensure GEMINI_API_KEY is set in functions/.env"
    );
  }
  const genAI = new GoogleGenerativeAI(apiKey);
  return genAI.getGenerativeModel({ model: "gemini-2.5-flash" });
}

// ---------------------------------------------------------------------------
// Helper: Call Gemini with retry logic
// ---------------------------------------------------------------------------
async function callGeminiWithRetry(model, prompt, maxRetries = 3) {
  for (let attempt = 1; attempt <= maxRetries; attempt++) {
    try {
      const result = await model.generateContent(prompt);
      const text = result.response.text();
      return text;
    } catch (error) {
      console.error(`Gemini attempt ${attempt} failed:`, error.message);
      if (attempt === maxRetries) throw error;
      // Exponential backoff: 1s, 2s, 4s
      await new Promise((r) => setTimeout(r, Math.pow(2, attempt - 1) * 1000));
    }
  }
}

// ---------------------------------------------------------------------------
// Helper: Parse JSON from Gemini response (handles markdown fences)
// ---------------------------------------------------------------------------
function parseGeminiJSON(text) {
  // Remove markdown code fences if present
  let cleaned = text.trim();
  if (cleaned.startsWith("```json")) {
    cleaned = cleaned.slice(7);
  } else if (cleaned.startsWith("```")) {
    cleaned = cleaned.slice(3);
  }
  if (cleaned.endsWith("```")) {
    cleaned = cleaned.slice(0, -3);
  }
  return JSON.parse(cleaned.trim());
}

// ===========================================================================
// FUNCTION 1: Smart Item Matching (Firestore Trigger)
// ===========================================================================
exports.onFoundItemCreated = functions
  .runWith({ timeoutSeconds: 60, memory: "256MB" })
  .firestore.document("items/{itemId}")
  .onCreate(async (snap, context) => {
    const newItem = snap.data();
    const itemId = context.params.itemId;

    // Only process Found items
    if (!newItem.type || newItem.type.toLowerCase() !== "found") {
      console.log("Not a Found item, skipping.");
      return null;
    }

    console.log(`Processing new Found item: ${itemId} - ${newItem.name}`);

    try {
      // 1. Fetch recent Lost items (last 30 days, status = "lost")
      const thirtyDaysAgo = Date.now() - 30 * 24 * 60 * 60 * 1000;
      const lostSnapshot = await db
        .collection("items")
        .where("type", "==", "Lost")
        .where("status", "==", "lost")
        .where("timestamp", ">=", thirtyDaysAgo)
        .orderBy("timestamp", "desc")
        .limit(20)
        .get();

      if (lostSnapshot.empty) {
        console.log("No recent lost items to compare against.");
        return null;
      }

      // 2. Build list of lost items for the prompt
      const lostItems = [];
      lostSnapshot.forEach((doc) => {
        const data = doc.data();
        lostItems.push({
          id: doc.id,
          name: data.name || "",
          description: data.description || "",
          location: data.location || "",
          date: data.date || "",
          postedByEmail: data.postedByEmail || "",
          postedBy: data.postedBy || "",
          fcmToken: data.fcmToken || "",
        });
      });

      // 3. Build Gemini prompt
      const prompt = `You are an AI assistant for a campus lost & found system.

A FOUND item was just reported:
- Name: ${newItem.name || ""}
- Description: ${newItem.description || ""}
- Location: ${newItem.location || ""}
- Date: ${newItem.date || ""}

Compare it against these LOST items and find potential matches.
Consider: semantic similarity, synonyms, brands, colors, categories, locations (nearby campus areas), spelling mistakes, and contextual meaning.

LOST ITEMS:
${lostItems.map((item, i) => `${i + 1}. [ID: ${item.id}] Name: "${item.name}", Description: "${item.description}", Location: "${item.location}", Date: "${item.date}"`).join("\n")}

Return ONLY valid JSON array (no markdown, no explanation):
[{"lostItemId":"...","confidence":85,"reason":"Both describe a blue water bottle found near the same campus area"}]

Rules:
- confidence: 0-100 integer
- Only include matches with confidence >= 60
- Maximum 5 matches, sorted by confidence descending
- reason: 1-2 sentence explanation of why items match
- Return empty array [] if no good matches found`;

      // 4. Call Gemini
      const model = getGeminiModel();
      const responseText = await callGeminiWithRetry(model, prompt);
      console.log("Gemini response:", responseText);

      // 5. Parse response
      let matches;
      try {
        matches = parseGeminiJSON(responseText);
      } catch (parseError) {
        console.error("Failed to parse Gemini response:", parseError.message);
        return null;
      }

      if (!Array.isArray(matches) || matches.length === 0) {
        console.log("No matches found by Gemini.");
        return null;
      }

      // 6. Save matches to Firestore and send notifications
      const batch = db.batch();
      const notificationPromises = [];

      for (const match of matches) {
        if (!match.lostItemId || !match.confidence) continue;
        if (match.confidence < 60) continue;

        // Find the corresponding lost item data
        const lostItem = lostItems.find((li) => li.id === match.lostItemId);
        if (!lostItem) continue;

        // Create match document
        const matchRef = db.collection("matches").doc();
        batch.set(matchRef, {
          foundItemId: itemId,
          lostItemId: match.lostItemId,
          confidence: Math.min(100, Math.max(0, match.confidence)),
          reason: match.reason || "Potential match detected by AI",
          foundItemName: newItem.name || "",
          lostItemName: lostItem.name || "",
          lostItemOwnerEmail: lostItem.postedByEmail || "",
          notified: false,
          timestamp: Date.now(),
          dismissed: false,
        });

        // Queue FCM notification if token exists
        if (lostItem.fcmToken) {
          notificationPromises.push(
            admin
              .messaging()
              .send({
                token: lostItem.fcmToken,
                notification: {
                  title: "🔍 Possible Match Found!",
                  body: `A found item "${newItem.name}" may match your lost "${lostItem.name}" (${match.confidence}% confidence)`,
                },
                data: {
                  type: "match",
                  lostItemId: match.lostItemId,
                  foundItemId: itemId,
                  confidence: String(match.confidence),
                },
                android: {
                  priority: "high",
                  notification: {
                    channelId: "match_notifications",
                    clickAction: "OPEN_MATCHES",
                  },
                },
              })
              .then(() => {
                console.log(`Notification sent to owner of ${lostItem.name}`);
              })
              .catch((err) => {
                console.error(`FCM send failed for ${lostItem.postedByEmail}:`, err.message);
              })
          );
        }
      }

      await batch.commit();
      console.log(`Saved ${matches.length} matches for found item ${itemId}`);

      // Send all notifications (don't block on failures)
      await Promise.allSettled(notificationPromises);

      return null;
    } catch (error) {
      console.error("Error in onFoundItemCreated:", error);
      return null;
    }
  });

// ===========================================================================
// FUNCTION 2: Content Moderation (Firestore Queue)
// ===========================================================================
exports.onModerationRequestCreated = functions
  .runWith({ timeoutSeconds: 30, memory: "256MB" })
  .firestore.document("moderation_requests/{requestId}")
  .onCreate(async (snap, context) => {
    const data = snap.data();
    const requestId = context.params.requestId;

    // Input validation
    const { name, description, location, userEmail } = data;
    if (!name || !description) {
      console.error("Invalid moderation request", requestId);
      return snap.ref.update({
         result: { approved: false, isSpam: true, isDuplicate: false, confidence: 100, reason: "Invalid empty fields." }
      });
    }

    try {
      // 1. Fetch recent items by the same user (last 24h) for duplicate check
      let recentItemsText = "None";
      if (userEmail) {
        const oneDayAgo = Date.now() - 24 * 60 * 60 * 1000;
        const recentSnapshot = await db
          .collection("items")
          .where("postedByEmail", "==", userEmail)
          .where("timestamp", ">=", oneDayAgo)
          .orderBy("timestamp", "desc")
          .limit(10)
          .get();

        if (!recentSnapshot.empty) {
          const recentItems = [];
          recentSnapshot.forEach((doc) => {
            const d = doc.data();
            recentItems.push(`- "${d.name}": ${d.description} (at ${d.location})`);
          });
          recentItemsText = recentItems.join("\n");
        }
      }

      // 2. Build moderation prompt
      const prompt = `You are a content moderator for a campus lost & found app.

Analyze this submission:
- Title: "${name}"
- Description: "${description}"
- Location: "${location || "not specified"}"

Recent items posted by the same user (last 24 hours):
${recentItemsText}

Return ONLY valid JSON (no markdown, no explanation):
{"approved":true,"isDuplicate":false,"isSpam":false,"confidence":0,"reason":""}

Detection rules:
- isSpam: true if content is gibberish, random characters, profanity, hate speech, clearly fake, or meaningless
- isDuplicate: true if the new submission is very similar (>80% semantic similarity) to one of the user's recent items
- approved: false if isSpam OR isDuplicate is true
- confidence: how confident you are in the flag (0-100)
- reason: brief 1-sentence explanation if not approved, empty string if approved
- Be lenient with legitimate lost/found reports — only flag obvious violations`;

      // 3. Call Gemini
      const model = getGeminiModel();
      const responseText = await callGeminiWithRetry(model, prompt);
      console.log(`Moderation response for ${requestId}:`, responseText);

      // 4. Parse response
      let result;
      try {
        result = parseGeminiJSON(responseText);
      } catch (parseError) {
        console.error("Failed to parse moderation response:", parseError.message);
        // Default to approved on parse failure
        return snap.ref.update({
          result: { approved: true, isDuplicate: false, isSpam: false, confidence: 0, reason: "" }
        });
      }

      // Write the result back to the document so the client can read it
      return snap.ref.update({
        result: {
          approved: result.approved !== false,
          isDuplicate: result.isDuplicate === true,
          isSpam: result.isSpam === true,
          confidence: Math.min(100, Math.max(0, result.confidence || 0)),
          reason: result.reason || "",
        }
      });
    } catch (error) {
      console.error("Error in onModerationRequestCreated:", error);
      // Default to approved on error to not block users
      return snap.ref.update({
        result: { approved: true, isDuplicate: false, isSpam: false, confidence: 0, reason: "" }
      });
    }
  });
