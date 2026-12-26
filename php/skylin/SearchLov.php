<?php
	require_once "Lov.php";
    class SearchLov extends Lov
    {
    	private $doInListValidationE = 'return $this->getLov()->doInListValidation();';
    	private $textStyleE;
    	
		function getClasses($base = '')
		{
			return trim(parent::getClasses($base).' sky-searchLovField');
		}

		function render()
		{
			$this->autoDetermineTableCol();
			if (!$this->getEditable())
			{
				return parent::render();
			}
			return '<div class="sky-searchLov" id="'.$this->getFullId().'_lov" style="'.parent::getStyle().'">
						<div class="sky-nestedTextField">'.parent::render().'</div>
						<button class="sky-search_lov_button" id="'.$this->getFullId().'xlov_button"><img src="skylin/images/search.png"></button>
						<div class="sky-search_lov_popup" id="'.$this->getFullId().'_lov_popup"></div>
					</div>';
		}
		
		function getStyle()
		{
			if ($this->textStyleE != null)
			{
				return eval($this->textStyleE);
			}
			return '';
		}
		
		function searchLovClick($id)
		{
			$this->setContextParam('row',$this->r()->getView()->getRowByLinkId($id));
			if (!$this->getEditable() || !$this->getRendered())
			{
				return;
			}
			Response::addMessage('setdiv',$this->getFullId().'_'.'lov_popup-'.$this->renderPopup());
			Response::addMessage('setprop',$this->getFullId().'_lov_dialog,class,sky-modalDialog sky-modalDialog-open');
		}// modalDialog-open
		
		function renderPopup()
		{
			$lov = $this->getLov();
			if ($lov->executeQueryOnOpen())
			{
			    $lov->executeQuery();
			}
			$rows = $lov->getRows();
			
			$table = $table.'<div class="sky-container">';
			foreach($lov->getUserFilterColumns() as $filter)
			{
				$table = $table.'<div class="sky-table-row" style="border-style:none">';
				$table = $table.'<div class="sky-col" style="border-style:none;white-space:nowrap"><div>'.self::escapeHtml($filter->getFilterLabel()).'</div></div>';
				$table = $table.'<div class="sky-col" style="width:100%;padding-left: 5px;border-style:none"><input class ="sky-searchLovFilter" sk_type="'.self::escapeHtml($lov->getHtmlInputType($filter->getFilterColumn())).'" filter="'.self::escapeHtml($filter->getFilterColumn()).'" style="width:100%;"></div>';
				$table = $table.'</div>';
			}
			$table = $table.'</div>';
			
			foreach($lov->getDisplayColumns() as $col)
			{
				$width = self::escapeHtml($col->getDisplayWidth()).'px';
				$table = $table.'<div class="sky-search_lov_heading" style="width: '.$width.'; min-width: '.$width.'; max-width: '.$width.'">'.self::escapeHtml($col->getDisplayLabel()).'</div>';
				$cols=$cols.$col->getDisplayColumn().',';
			}
			if (strlen($cols) > 0)
			{
				$cols = substr($cols,0,strlen($cols) - 1);
			}
			$table = $table.'<div style="max-height: 60vh;overflow-y:auto;overflow-x:hidden;">';
			$table = $table.'<div class="sky-search_lov_container" cols="'.self::escapeHtml($cols).'">';
			foreach ($rows as $row)
			{
				$table = $table.'<div id="'.$this->getFullId().'X'.$row->getLinkId().'" class="sky-search_lov_table-row">';
				foreach($lov->getDisplayColumns() as $col)
				{
					$width = self::escapeHtml($col->getDisplayWidth()).'px';
					$table = $table.'<div class="sky-search_lov_col" style="width: '.$width.'; min-width: '.$width.'; max-width: '.$width.'">'.self::escapeHtml($row->getValue($col->getDisplayColumn())).'</div>';
				}
				
				$table = $table.'</div>';
			}
			$table = $table.'</div>';
			$table = $table.'</div>';
			
			//$table=$table.'<button class="sky-search_lov_close"><img src="'.$_SESSION['WEB_APP'].'/skylin/images/tab_close.png"></button>';
			$table=$table.'<button class="sky-search_lov_close"><img src="skylin/images/tab_close.png"></button>';
			
			return '<div class="sky-search_lov_popup" id="'.$this->getFullId().'_lov_popup">
						<div id="'.$this->getFullId().'_lov_dialog" class="sky-modalDialog">
							<div style="width: '.self::escapeHtml($lov->getWidth()).'px;">
									'.$table.'
							</div>
						</div>
					</div>';
		}
		
		function refresh()
		{
			//Response::addMessage('setdiv',$this->getFullId().'_lov-'.$this->render());
			Response::addMessage('setdiv',$this->getFullId().'_lov-'.$this->renderInContext($this->getContext()));
		}
		
		function valueChange_step1($linkId,$value)
		{
			/*
			if (eval($this->doInListValidationE))
			{
				$this->setRow($linkId);
				$lov = $this->getLov();
				$toBeSelected = $lov->findRowByUserInput($this->c('col'),$value);
				if (java_is_null($toBeSelected) && !(is_null($value) || strlen($value.'') == 0))
				{
					$this->setError('Value not in list',$this->getFullId());
					return;
				}
				if (!java_is_null($toBeSelected))
				{
					$this->selectRow($linkId,$toBeSelected->getLinkId());
				}
				else
				{
					$this->selectRow($linkId,null);
				}
			}
			else
			{
				parent::valueChange($linkId,$value);
			}
			*/
			
			$this->setRow($linkId);
			if (eval($this->doInListValidationE))
			{
				$lov = $this->getLov();
				$toBeSelected = $lov->findRowByUserInput($this->c('col'),$value);
				if (java_is_null($toBeSelected) && !(is_null($value) || strlen($value.'') == 0))
				{
					$this->setError('Value not in list',$this->getFullId());
					return false;
				}
			}
			
			return parent::valueChange_step1($linkId,$value);
		}
		
		
		function selectRow($rowId,$lovRowId)
		{
			$_REQUEST['SKYLIN_LOV_ROW_SELECTED'] = true;
			parent::selectRow($rowId,$lovRowId);
		}
		
		function setError($result,$id)
		{
			if ($_REQUEST['SKYLIN_LOV_ROW_SELECTED'])
			{
				if ($result != null)
				{
					Response::error($result);
				}
			}
			else
			{
				parent::setError($result,$id);
			}
		}
		
		function setInListValidation($v)
		{
			$this->doInListValidationE = Expression::flag($v);
			return $this;
		}
		
		function setInListValidationE($v)
		{
			$this->doInListValidationE = Expression::toExpression($v);
			return $this;
		}		

		function setTextStyle($s)
		{
			$this->textStyleE = Expression::literal($s);
			return $this;
		}
		function setTextStyleE($s)
		{
			$this->textStyleE = Expression::toExpression($s);
			return $this;
		}
	}
	
	if (isset($_POST['searchLovClick'])) 
	{
		require "InitRequest.php"; 
		$s = explode('x',$_POST['searchLovClick'],5);
		Application::getApplication($s[1])->getComponent($s[2])->searchLovClick($s[3]);
		Response::send();
	}
	
	if (isset($_POST['selectLovRow'])) 
	{
		require "InitRequest.php"; 
		$ss = explode('X',$_POST['selectLovRow'],2);
		$s = explode('x',$ss[0],4);
		$com = Application::getApplication($s[1])->getComponent($s[2]);
		$com->selectRow($s[3],$ss[1]);
		$com->refresh();
		Response::send();
	}
?>