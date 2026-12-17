<?php
require_once "Lov.php";
/**
 * A drop-down of the rows of the column's list view. The text of each option is escaped. An editable drop-down sits in
 * the same tip as a TextField (id_tip), so a validation error draws the red frame with the error as tooltip, after a
 * choice and while validate() is active.
 */
class ChoiceLov extends Lov
{
	function render()
	{
		$this->autoDetermineTableCol();
		$lov = $this->getLov();
		if ($lov == null)
		{
			return;
		}
		if ($lov->executeQueryOnOpen())
		{
		    $lov->executeQuery();
		}
		$rows = $lov->getRows();
		$fullId = $this->getFullId();
		$value = $this->getValue();
		$render = '';
		$selectedDisplay = null;
		foreach($rows as $row)
		{
			$display = null;
			foreach($lov->getDisplayColumns() as $col)
			{
				if ($display != null)
				{
					$display = $display.$lov->getSeperator();
				}
				$display=$display.$row->getValue($col->getDisplayColumn());
			}
			$display = self::escapeHtml($display);
			$selected = null;
			$lovColValue = $row->getValue($this->c('col'));
			if ((is_null($lovColValue) && is_null($value)) 
			    || (!is_null($lovColValue) && !is_null($value) && $lovColValue == $value))
			{
				$selected='selected';
				$selectedDisplay = $display;
				
			}
			$render=$render.'<option value="'.$fullId.'X'.$row->getLinkId().'" '.$selected.'>'.$display.'</option>';
		}
		
		if (!$this->getEditable())
		{
			return '<div id="'.$fullId.'" class="sky-label" '.$this->getStyleFull().'>'.$selectedDisplay.'</div>';
		}
		else if (is_null($selectedDisplay))
		{
			$render='<option class="sky-blank" selected></option>'.$render;
		}
		
		return 	$this->getTipMarkup($fullId, $this->getValidationError())
				.'<select id="'.$fullId.'" class="sky-choiceLov" '.$this->getStyleFull().'>'
					.$render.
				'</select></div>';
	}
}
if (isset($_POST['selectChoiceLovRow'])) 
{
	require "InitRequest.php"; ;
	$ss = explode('X',$_POST['selectChoiceLovRow'],2);
	$s = explode('x',$ss[0],4);
	Application::getApplication($s[1])->getComponent($s[2])->selectRow($s[3],$ss[1]);
	Response::send();
	}
?>