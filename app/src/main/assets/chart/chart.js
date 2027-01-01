(function () {
  'use strict';

  function reportError(err) {
    var msg = (err && err.message) ? err.message : String(err);
    if (window.CryptoDivAndroid && typeof window.CryptoDivAndroid.onChartError === 'function') {
      window.CryptoDivAndroid.onChartError(msg);
    }
  }

  function drawRoundedRect(ctx, x, y, w, h, r) {
    var radius = Math.min(r, w / 2, h / 2);
    ctx.beginPath();
    ctx.moveTo(x + radius, y);
    ctx.lineTo(x + w - radius, y);
    ctx.quadraticCurveTo(x + w, y, x + w, y + radius);
    ctx.lineTo(x + w, y + h - radius);
    ctx.quadraticCurveTo(x + w, y + h, x + w - radius, y + h);
    ctx.lineTo(x + radius, y + h);
    ctx.quadraticCurveTo(x, y + h, x, y + h - radius);
    ctx.lineTo(x, y + radius);
    ctx.quadraticCurveTo(x, y, x + radius, y);
    ctx.closePath();
  }

  try {
    if (typeof LightweightCharts === 'undefined') {
      reportError('LightweightCharts bundle failed to load.');
      return;
    }

    const root = document.getElementById('chart-root');
    const legendEl = document.getElementById('legend');

    let currentBg = '#131722';
    let currentSymbol = '';
    let currentTimeframe = '';
    let latestCandle = null;
    let candleByTime = new Map();

    // ---- Series Primitives (Lightweight Charts v5 ISeriesPrimitive) ----

    class RsiBandPrimitive {
      constructor(upper, lower) {
        this._upper = upper;
        this._lower = lower;
        this._series = null;
        this._requestUpdate = null;
      }
      setLevels(upper, lower) {
        this._upper = upper;
        this._lower = lower;
        if (this._requestUpdate) this._requestUpdate();
      }
      attached(param) {
        this._series = param.series;
        this._requestUpdate = param.requestUpdate;
      }
      detached() {
        this._series = null;
        this._requestUpdate = null;
      }
      paneViews() {
        const self = this;
        return [{
          zOrder() { return 'bottom'; },
          renderer() {
            return {
              draw(target) {
                if (!self._series) return;
                const yUpper = self._series.priceToCoordinate(self._upper);
                const yLower = self._series.priceToCoordinate(self._lower);
                if (yUpper === null || yLower === null) return;
                target.useBitmapCoordinateSpace((scope) => {
                  const ctx = scope.context;
                  const w = scope.bitmapSize.width;
                  const top = Math.round(Math.min(yUpper, yLower) * scope.verticalPixelRatio);
                  const bottom = Math.round(Math.max(yUpper, yLower) * scope.verticalPixelRatio);

                  ctx.save();
                  ctx.fillStyle = 'rgba(240, 185, 11, 0.08)';
                  ctx.fillRect(0, top, w, bottom - top);

                  ctx.strokeStyle = 'rgba(132, 142, 156, 0.45)';
                  ctx.lineWidth = Math.max(1, Math.round(scope.verticalPixelRatio));
                  ctx.setLineDash([4 * scope.horizontalPixelRatio, 4 * scope.horizontalPixelRatio]);

                  ctx.beginPath();
                  ctx.moveTo(0, top);
                  ctx.lineTo(w, top);
                  ctx.moveTo(0, bottom);
                  ctx.lineTo(w, bottom);
                  ctx.stroke();
                  ctx.restore();
                });
              },
            };
          },
        }];
      }
    }

    class DivergencePrimitive {
      constructor() {
        this._items = [];
        this._chart = null;
        this._series = null;
        this._requestUpdate = null;
      }
      setItems(items) {
        this._items = items || [];
        if (this._requestUpdate) this._requestUpdate();
      }
      attached(param) {
        this._chart = param.chart;
        this._series = param.series;
        this._requestUpdate = param.requestUpdate;
      }
      detached() {
        this._chart = null;
        this._series = null;
        this._requestUpdate = null;
      }
      paneViews() {
        const self = this;
        return [{
          zOrder() { return 'top'; },
          renderer() {
            return {
              draw(target) {
                if (!self._chart || !self._series || !self._items.length) return;
                const ts = self._chart.timeScale();
                target.useBitmapCoordinateSpace((scope) => {
                  const ctx = scope.context;
                  const hpr = scope.horizontalPixelRatio;
                  const vpr = scope.verticalPixelRatio;

                  ctx.save();
                  for (const item of self._items) {
                    const x1 = ts.timeToCoordinate(item.t1);
                    const x2 = ts.timeToCoordinate(item.t2);
                    const y1 = self._series.priceToCoordinate(item.v1);
                    const y2 = self._series.priceToCoordinate(item.v2);
                    if (x1 === null || x2 === null || y1 === null || y2 === null) continue;

                    const bx1 = Math.round(x1 * hpr);
                    const bx2 = Math.round(x2 * hpr);
                    const by1 = Math.round(y1 * vpr);
                    const by2 = Math.round(y2 * vpr);

                    const color = item.isBull ? '#0ECB81' : '#F6465D';
                    ctx.strokeStyle = color;
                    ctx.lineWidth = Math.max(1.5, 2 * hpr);
                    ctx.setLineDash(item.isHidden ? [5 * hpr, 3 * hpr] : []);
                    ctx.beginPath();
                    ctx.moveTo(bx1, by1);
                    ctx.lineTo(bx2, by2);
                    ctx.stroke();
                    ctx.setLineDash([]);

                    ctx.fillStyle = color;
                    ctx.beginPath();
                    ctx.arc(bx1, by1, 3 * hpr, 0, Math.PI * 2);
                    ctx.arc(bx2, by2, 3.5 * hpr, 0, Math.PI * 2);
                    ctx.fill();

                    const label = item.label;
                    const fontSize = Math.round(10 * vpr);
                    ctx.font = `bold ${fontSize}px -apple-system, sans-serif`;
                    const textW = ctx.measureText(label).width;
                    const padX = 5 * hpr;
                    const padY = 3 * vpr;
                    const boxW = textW + padX * 2;
                    const boxH = fontSize + padY * 2;
                    const boxX = bx2 - boxW / 2;
                    const boxY = item.isBull ? by2 + 6 * vpr : by2 - boxH - 6 * vpr;

                    ctx.fillStyle = color;
                    drawRoundedRect(ctx, boxX, boxY, boxW, boxH, 3 * hpr);
                    ctx.fill();

                    ctx.fillStyle = '#0B0E11';
                    ctx.textBaseline = 'middle';
                    ctx.textAlign = 'center';
                    ctx.fillText(label, boxX + boxW / 2, boxY + boxH / 2);

                    if (item.confirmTime) {
                      const xc = ts.timeToCoordinate(item.confirmTime);
                      if (xc !== null) {
                        ctx.fillStyle = '#F0B90B';
                        ctx.beginPath();
                        ctx.arc(Math.round(xc * hpr), by2, 2.5 * hpr, 0, Math.PI * 2);
                        ctx.fill();
                      }
                    }
                  }
                  ctx.restore();
                });
              },
            };
          },
        }];
      }
    }

    class PositionBoxPrimitive {
      constructor() {
        this._boxes = [];
        this._chart = null;
        this._series = null;
        this._requestUpdate = null;
      }
      setBoxes(boxes) {
        this._boxes = boxes || [];
        if (this._requestUpdate) this._requestUpdate();
      }
      attached(param) {
        this._chart = param.chart;
        this._series = param.series;
        this._requestUpdate = param.requestUpdate;
      }
      detached() {
        this._chart = null;
        this._series = null;
        this._requestUpdate = null;
      }
      paneViews() {
        const self = this;
        return [{
          zOrder() { return 'normal'; },
          renderer() {
            return {
              draw(target) {
                if (!self._chart || !self._series || !self._boxes.length) return;
                const ts = self._chart.timeScale();
                target.useBitmapCoordinateSpace((scope) => {
                  const ctx = scope.context;
                  const hpr = scope.horizontalPixelRatio;
                  const vpr = scope.verticalPixelRatio;

                  ctx.save();
                  for (const box of self._boxes) {
                    const xStart = ts.timeToCoordinate(box.startTime);
                    const xEnd = ts.timeToCoordinate(box.endTime);
                    const yEntry = self._series.priceToCoordinate(box.entry);
                    const ySl = self._series.priceToCoordinate(box.sl);
                    const yTp = self._series.priceToCoordinate(box.tp);
                    if (xStart === null || yEntry === null || ySl === null || yTp === null) continue;

                    const bx1 = Math.round(xStart * hpr);
                    const bx2 = xEnd !== null
                      ? Math.max(bx1 + Math.round(48 * hpr), Math.round(xEnd * hpr))
                      : bx1 + Math.round(70 * hpr);
                    const w = bx2 - bx1;
                    const byEntry = Math.round(yEntry * vpr);
                    const bySl = Math.round(ySl * vpr);
                    const byTp = Math.round(yTp * vpr);

                    ctx.fillStyle = 'rgba(14, 203, 129, 0.16)';
                    ctx.fillRect(bx1, Math.min(byEntry, byTp), w, Math.abs(byTp - byEntry));

                    ctx.fillStyle = 'rgba(246, 70, 93, 0.16)';
                    ctx.fillRect(bx1, Math.min(byEntry, bySl), w, Math.abs(bySl - byEntry));

                    const drawLine = (y, color) => {
                      ctx.strokeStyle = color;
                      ctx.lineWidth = Math.max(1, Math.round(1.2 * vpr));
                      ctx.beginPath();
                      ctx.moveTo(bx1, y);
                      ctx.lineTo(bx2, y);
                      ctx.stroke();
                    };
                    drawLine(byTp, '#0ECB81');
                    drawLine(byEntry, '#F0B90B');
                    drawLine(bySl, '#F6465D');

                    const fontSize = Math.round(9.5 * vpr);
                    ctx.font = `bold ${fontSize}px -apple-system, sans-serif`;
                    ctx.textAlign = 'left';
                    ctx.textBaseline = 'middle';

                    ctx.fillStyle = '#0ECB81';
                    ctx.fillText(`TP ${box.tpLabel} (${box.rrLabel})`, bx1 + 4 * hpr, byTp - 7 * vpr);
                    ctx.fillStyle = '#F0B90B';
                    ctx.fillText(`${box.isLong ? 'LONG' : 'SHORT'} ${box.entryLabel}`, bx1 + 4 * hpr, byEntry - 7 * vpr);
                    ctx.fillStyle = '#F6465D';
                    ctx.fillText(`SL ${box.slLabel}`, bx1 + 4 * hpr, bySl + 8 * vpr);
                  }
                  ctx.restore();
                });
              },
            };
          },
        }];
      }
    }

    // ---- Create Single Multi-Pane Chart (Native Panes API v5) ----

    const chart = LightweightCharts.createChart(root, {
      width: Math.max(root.clientWidth, 320),
      height: Math.max(root.clientHeight, 360),
      layout: {
        background: { type: LightweightCharts.ColorType.Solid, color: currentBg },
        textColor: '#EAECEF',
        attributionLogo: true,
      },
      grid: {
        vertLines: { color: '#1E222D' },
        horzLines: { color: '#1E222D' },
      },
      crosshair: {
        mode: LightweightCharts.CrosshairMode.Magnet,
        vertLine: {
          color: '#848E9C',
          width: 1,
          style: LightweightCharts.LineStyle.Dashed,
          labelBackgroundColor: '#1E2329',
        },
        horzLine: {
          color: '#848E9C',
          width: 1,
          style: LightweightCharts.LineStyle.Dashed,
          labelBackgroundColor: '#1E2329',
        },
      },
      rightPriceScale: {
        borderColor: '#2B3139',
      },
      timeScale: {
        borderColor: '#2B3139',
        timeVisible: true,
        secondsVisible: false,
        rightOffset: 8,
      },
    });

    // Pane 0: Candlesticks
    const candleSeries = chart.addSeries(LightweightCharts.CandlestickSeries, {
      upColor: '#089981',
      downColor: '#F23645',
      borderVisible: false,
      wickUpColor: '#089981',
      wickDownColor: '#F23645',
    }, 0);

    // Pane 1: RSI
    const rsiSeries = chart.addSeries(LightweightCharts.LineSeries, {
      color: '#F0B90B',
      lineWidth: 2,
      priceLineVisible: false,
      lastValueVisible: true,
    }, 1);

    // Pane 2: MACD (4-color histogram + MACD line + Signal line)
    const macdHistSeries = chart.addSeries(LightweightCharts.HistogramSeries, {
      priceLineVisible: false,
      lastValueVisible: false,
    }, 2);
    const macdLineSeries = chart.addSeries(LightweightCharts.LineSeries, {
      color: '#2962FF',
      lineWidth: 1.5,
      priceLineVisible: false,
      lastValueVisible: true,
    }, 2);
    const macdSignalSeries = chart.addSeries(LightweightCharts.LineSeries, {
      color: '#FF6D00',
      lineWidth: 1.5,
      priceLineVisible: false,
      lastValueVisible: false,
    }, 2);

    const panes = chart.panes();
    if (panes.length >= 3) {
      panes[0].setStretchFactor(3.4);
      panes[1].setStretchFactor(1.1);
      panes[2].setStretchFactor(1.1);
    }

    const rsiBandPrimitive = new RsiBandPrimitive(70, 30);
    rsiSeries.attachPrimitive(rsiBandPrimitive);

    const priceDivPrimitive = new DivergencePrimitive();
    candleSeries.attachPrimitive(priceDivPrimitive);

    const rsiDivPrimitive = new DivergencePrimitive();
    rsiSeries.attachPrimitive(rsiDivPrimitive);

    const macdDivPrimitive = new DivergencePrimitive();
    macdLineSeries.attachPrimitive(macdDivPrimitive);

    const positionBoxPrimitive = new PositionBoxPrimitive();
    candleSeries.attachPrimitive(positionBoxPrimitive);

    function fmt(v) {
      if (v === undefined || v === null || !isFinite(v)) return '--';
      const a = Math.abs(v);
      if (a >= 1000) return v.toFixed(2);
      if (a >= 1) return v.toFixed(4);
      if (a >= 0.01) return v.toFixed(5);
      return v.toFixed(6);
    }

    function updateLegend(candle, rsiVal, macdVal) {
      if (!candle) {
        legendEl.innerHTML = `<span class="leg-sym">${currentSymbol} ${currentTimeframe}</span>`;
        return;
      }
      const chg = candle.open > 0 ? ((candle.close - candle.open) / candle.open) * 100 : 0;
      const cls = chg >= 0 ? 'leg-up' : 'leg-down';
      const sign = chg >= 0 ? '+' : '';
      const rsiTxt = rsiVal !== undefined && isFinite(rsiVal) ? rsiVal.toFixed(1) : '--';
      const macdTxt = macdVal !== undefined && isFinite(macdVal) ? macdVal.toFixed(4) : '--';

      legendEl.innerHTML =
        `<span class="leg-sym">${currentSymbol} ${currentTimeframe}</span>` +
        `<span><span class="leg-lbl">O</span><span class="leg-val">${fmt(candle.open)}</span></span>` +
        `<span><span class="leg-lbl">H</span><span class="leg-val">${fmt(candle.high)}</span></span>` +
        `<span><span class="leg-lbl">L</span><span class="leg-val">${fmt(candle.low)}</span></span>` +
        `<span><span class="leg-lbl">C</span><span class="${cls}">${fmt(candle.close)} (${sign}${chg.toFixed(2)}%)</span></span>` +
        `<span><span class="leg-lbl">RSI</span><span class="leg-val">${rsiTxt}</span></span>` +
        `<span><span class="leg-lbl">MACD</span><span class="leg-val">${macdTxt}</span></span>`;
    }

    chart.subscribeCrosshairMove((param) => {
      if (!param || !param.time) {
        updateLegend(latestCandle, latestCandle ? latestCandle._rsi : undefined, latestCandle ? latestCandle._macd : undefined);
        return;
      }
      const bar = candleByTime.get(param.time);
      const rsiData = param.seriesData ? param.seriesData.get(rsiSeries) : null;
      const macdData = param.seriesData ? param.seriesData.get(macdLineSeries) : null;
      updateLegend(
        bar || latestCandle,
        rsiData ? rsiData.value : undefined,
        macdData ? macdData.value : undefined,
      );
    });

    function syncSize() {
      if (root.clientWidth > 0 && root.clientHeight > 0) {
        chart.applyOptions({
          width: root.clientWidth,
          height: root.clientHeight,
        });
      }
    }

    if (typeof ResizeObserver !== 'undefined') {
      const ro = new ResizeObserver(syncSize);
      ro.observe(root);
    }
    window.addEventListener('resize', syncSize);

    window.CryptoDivChart = {
      setTheme(bgHex) {
        currentBg = bgHex || '#131722';
        document.body.style.background = currentBg;
        chart.applyOptions({
          layout: {
            background: { type: LightweightCharts.ColorType.Solid, color: currentBg },
          },
        });
      },

      render(payload) {
        try {
          if (!payload) return;
          syncSize();
          currentSymbol = payload.symbol || '';
          currentTimeframe = payload.timeframe || '';

          if (payload.backgroundHex) {
            this.setTheme(payload.backgroundHex);
          }

          rsiBandPrimitive.setLevels(payload.rsiOverbought || 70, payload.rsiOversold || 30);

          const candles = payload.candles || [];
          candleByTime.clear();
          for (const c of candles) {
            candleByTime.set(c.time, c);
          }

          candleSeries.setData(candles);
          rsiSeries.setData(payload.rsi || []);
          macdHistSeries.setData(payload.macdHistogram || []);
          macdLineSeries.setData(payload.macdLine || []);
          macdSignalSeries.setData(payload.macdSignal || []);

          priceDivPrimitive.setItems(payload.priceDivergences || []);
          rsiDivPrimitive.setItems(payload.rsiDivergences || []);
          macdDivPrimitive.setItems(payload.macdDivergences || []);
          positionBoxPrimitive.setBoxes(payload.positionBoxes || []);

          if (candles.length > 0) {
            latestCandle = candles[candles.length - 1];
            const lastRsi = payload.rsi && payload.rsi.length ? payload.rsi[payload.rsi.length - 1].value : undefined;
            const lastMacd = payload.macdLine && payload.macdLine.length ? payload.macdLine[payload.macdLine.length - 1].value : undefined;
            latestCandle._rsi = lastRsi;
            latestCandle._macd = lastMacd;
            updateLegend(latestCandle, lastRsi, lastMacd);

            if (payload.fitContent) {
              const visibleBars = Math.min(candles.length, 110);
              chart.timeScale().setVisibleLogicalRange({
                from: Math.max(0, candles.length - visibleBars),
                to: candles.length + 6,
              });
            }
          } else {
            latestCandle = null;
            updateLegend(null, undefined, undefined);
          }
        } catch (err) {
          reportError(err);
        }
      },
    };

    if (window.CryptoDivAndroid && typeof window.CryptoDivAndroid.onChartReady === 'function') {
      window.CryptoDivAndroid.onChartReady();
    }
  } catch (err) {
    reportError(err);
  }
})();
