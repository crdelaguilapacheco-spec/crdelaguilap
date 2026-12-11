export interface GeminiSkillInfo {
  id: string;
  title: string;
  badge: string;
  summary: string;
  installCommand: string;
  sampleCliCommand: string;
  highlights: string[];
}

export interface GroundedSource {
  title: string;
  uri: string;
}

export interface GroundedResult {
  text: string;
  searchQueries: string[];
  sources: GroundedSource[];
  modelUsed: string;
}

export type VideoGenerationModel =
  | 'firebase-ai-motion'
  | 'veo-3.0-generate-001'
  | 'gemini-3-pro-image'
  | 'gemini-38-flash-director'
  | 'veo-2.0-generate-001';

export interface VideoModelOption {
  id: VideoGenerationModel;
  label: string;
  badge: string;
  description: string;
}

export type AspectRatio = '16:9' | '9:16';
export type VideoResolution = '720p' | '1080p';

export interface GeneratedVideoClip {
  id: string;
  videoUrl: string;
  sourcePhotoUrl: string;
  prompt: string;
  aspectRatio: AspectRatio;
  durationSeconds: number;
  resolution: VideoResolution;
  modelUsed: string;
  directorSummary: string;
  timestamp: number;
}

export interface RoadmapStep {
  title: string;
  duration: string;
  topics: string[];
  resources: string[];
  completed?: boolean;
}

export interface GeneratedRoadmap {
  topic: string;
  level: string;
  summary: string;
  modules: RoadmapStep[];
  markdown: string;
  createdAt: number;
}

export interface DownloadItem {
  id: string;
  name: string;
  sizeBytes: number;
  mimeType: string;
  url: string;
  sourceUrl?: string;
  timestamp: number;
}
