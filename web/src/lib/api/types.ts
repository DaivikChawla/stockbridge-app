import type { components } from "./schema";

/** Short names for the generated API shapes (backend/openapi.json → schema.d.ts). */
type S = components["schemas"];
export type Me = S["Me"];
export type SessionOut = S["SessionOut"];
export type RouteOut = S["RouteOut"];
export type ShopOut = S["ShopOut"];
export type RouteTwinOut = S["RouteTwinOut"];
export type TwinLot = S["TwinLotOut"];
export type TwinCell = S["TwinCellOut"];
export type TwinDay = S["TwinDayOut"];
export type TwinShop = S["TwinShopOut"];
export type AgentCycleOut = S["AgentCycleOut"];
export type AgentCycleDetail = S["AgentCycleDetail"];
export type TraceLine = S["TraceLine"];
export type MoveOut = S["MoveOut"];
export type RequestOut = S["RequestOut"];
export type EventOut = S["EventOut"];
export type EventType = S["EventType"];
export type CatalogueItem = S["CatalogueItemOut"];
export type Role = S["UserOut"]["role"];
export type RoutePlanOut = S["RoutePlanOut"];
export type StopOut = S["StopOut"];
export type RouteChangeOut = S["RouteChangeOut"];
export type Policy = S["Policy"];
export type ConsentStatus = S["ConsentStatus"];
export type UserDetail = S["UserDetail"];
